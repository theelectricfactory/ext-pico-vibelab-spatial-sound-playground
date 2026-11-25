package com.pico.theelectricfactory.vibelab.content

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PolygonFillMode
import com.pico.spatial.core.ecs.resource.ResourceLoadingException
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.base.AnchorUpdate
import com.pico.spatial.sense.base.TrackingState
import com.pico.spatial.sense.mesh.MeshAnchor
import com.pico.spatial.sense.mesh.MeshTrackingManager
import java.util.UUID
import kotlin.math.sqrt

private const val TAG = "RoomOcclusion"

/**
 * The scene node that carries the occlusion material: a hidden helper authored in the Spatial
 * Editor with a Shader Graph material built from the Occlusion Surface node. Its material is
 * reused on the room mesh; the node itself is disabled.
 */
internal const val OCCLUSION_PROBE_NODE = "OcclusionProbe"

/**
 * How far the glow copy of the room mesh sits in front of the occluding one (m), so the two don't
 * fight over the same depth.
 */
private const val GLOW_OFFSET = 0.01f

/**
 * How much farther than it is the glow is sorted against the panels (m): far enough that it always
 * draws before them, wherever the user stands — see [SortAsUIElementComponent].
 */
private const val GLOW_SORT_BIAS = -100f

/**
 * Real objects hide the SoundShapes: the system's scan of the room (its spatial mesh) is rebuilt
 * as invisible geometry with the occlusion material, so a shape behind a wall, a sofa or a person
 * is not drawn there.
 *
 * With a [glowMaterial] (see [RoomGlow]) each piece also gets a copy pushed [GLOW_OFFSET] toward the
 * user along its normals, carrying the orbs' light on the room.
 *
 * The mesh grows as the user looks around: a part of the room not seen yet does not occlude.
 * The entities have no collider and no `InteractableComponent`, so taps and drags never hit them.
 *
 * Without [material] (no [OCCLUSION_PROBE_NODE] in the scene) it falls back to a visible wireframe,
 * which shows that the scan arrives but occludes nothing.
 *
 * Needs full space — the Stage. Start once [root] is in the Stage; [stop] releases everything.
 */
internal class RoomOcclusion(material: Material?, private val glowMaterial: Material?) {
    /** Parent of the mesh pieces. Add it to the Stage's content before [start]. */
    val root = Entity().apply { setName("RoomOcclusion") }

    private val material: Material =
        material
            ?: UnlitMaterial.create().apply {
                Log.w(TAG, "No '$OCCLUSION_PROBE_NODE' material in the scene; showing a wireframe")
                setBaseColor(Color4(0.4f, 0.8f, 1f, 1f))
                setPolygonFillMode(PolygonFillMode.LINE)
            }

    /** One scanned piece of the room: the occluder and, with [glowMaterial], its glow copy. */
    private class Piece(
        val entity: Entity,
        val mesh: MeshResource,
        val glow: Entity?,
        val glowMesh: MeshResource?,
    )

    private val pieces = HashMap<UUID, Piece>()
    private var subscription: Cancellable? = null
    private val main = Handler(Looper.getMainLooper())

    /**
     * Starts the mesh tracking — again if it already ran, so a start made before the user allowed
     * [SPATIAL_DATA_PERMISSION] (which delivers nothing) is replaced by a working one.
     */
    fun start() {
        if (subscription != null) {
            subscription?.cancel()
            MeshTrackingManager.stop()
        }
        // Subscribe first, so no update is missed. Entities are touched on the main thread only.
        subscription = MeshTrackingManager.subscribeAnchorUpdate { update ->
            main.post { apply(update) }
        }
        MeshTrackingManager.start()
    }

    fun stop() {
        // Never started when the user didn't allow the room's data.
        if (subscription != null) MeshTrackingManager.stop()
        subscription?.cancel()
        subscription = null
        main.removeCallbacksAndMessages(null)
        pieces.values.forEach { it.release() }
        pieces.clear()
        RoomGeometry.clear()
        root.destroy()
    }

    /**
     * A piece can arrive with no geometry yet (or lose it), and building a mesh from it throws
     * ("Need Positions"), which would take the app down. Empty pieces are skipped or dropped; a
     * piece first seen empty is added once it has geometry. Any other mesh the SDK refuses is logged
     * and skipped rather than taking the app down.
     */
    private fun apply(update: AnchorUpdate<MeshAnchor>) {
        if (subscription == null || MeshTrackingManager.state != TrackingState.RUNNING) return
        val anchor = update.anchor
        try {
            when (update.event) {
                AnchorUpdate.Event.ADDED,
                AnchorUpdate.Event.UPDATED -> {
                    val piece = pieces[anchor.anchorUUID]
                    when {
                        !anchor.hasGeometry() -> {
                            pieces.remove(anchor.anchorUUID)?.release()
                            RoomGeometry.remove(anchor.anchorUUID)
                        }
                        piece == null -> add(anchor)
                        else -> update(piece, anchor)
                    }
                    // The same triangles for LineOfSight, so panels can keep clear of the room.
                    if (anchor.hasGeometry()) RoomGeometry.put(anchor)
                }
                AnchorUpdate.Event.REMOVED -> {
                    pieces.remove(anchor.anchorUUID)?.release()
                    RoomGeometry.remove(anchor.anchorUUID)
                }
                else -> Unit
            }
        } catch (e: ResourceLoadingException) {
            Log.w(TAG, "Skipped a room piece the SDK refused", e)
        }
    }

    private fun add(anchor: MeshAnchor) {
        val mesh =
            MeshResource.createWithMeshModel(
                model = anchor.toMeshModel(),
                bounds = anchor.bounds(),
                name = "room_mesh",
            )
        val entity = ModelEntity(mesh, material)
        place(entity, anchor)
        root.addChild(entity)

        // Registered before the glow, so the occluder is cleaned up even if the glow is refused.
        val piece = Piece(entity, mesh, glow = null, glowMesh = null)
        pieces[anchor.anchorUUID] = piece
        if (glowMaterial != null) {
            try {
                val glowMesh =
                    MeshResource.createWithMeshModel(
                        model = glowModel(anchor, entity),
                        bounds = anchor.bounds(),
                        name = "room_glow",
                    )
                val glow = ModelEntity(glowMesh, glowMaterial)
                // Drawn before every panel: a panel's transparent corners still write depth, so a
                // glow drawn after it is cut out around the panel's rectangle. Sorted by its own
                // centre (often right under the user), the room piece would come after a panel
                // floating over it.
                glow.components.set(SortAsUIElementComponent(distanceBias = GLOW_SORT_BIAS))
                place(glow, anchor)
                root.addChild(glow)
                pieces[anchor.anchorUUID] = Piece(entity, mesh, glow, glowMesh)
            } catch (e: ResourceLoadingException) {
                Log.w(TAG, "No glow for a room piece", e)
            }
        }
    }

    private fun update(piece: Piece, anchor: MeshAnchor) {
        piece.mesh.replaceWithMeshModel(model = anchor.toMeshModel(), bounds = anchor.bounds())
        piece.entity.components[ModelComponent::class.java]?.mesh = piece.mesh
        place(piece.entity, anchor)
        if (piece.glow != null && piece.glowMesh != null) {
            place(piece.glow, anchor)
            piece.glowMesh.replaceWithMeshModel(
                model = glowModel(anchor, piece.entity),
                bounds = anchor.bounds(),
            )
            piece.glow.components[ModelComponent::class.java]?.mesh = piece.glowMesh
        }
    }

    private fun Piece.release() {
        entity.destroy()
        mesh.close()
        glow?.destroy()
        glowMesh?.close()
    }

    /** The anchor's transform is in the Stage's space; [root] converts it to its own. */
    private fun place(entity: Entity, anchor: MeshAnchor) {
        val position = root.convertPositionFrom(anchor.transform.position, null)
        val rotation = root.convertRotationFrom(anchor.transform.rotation.toQuat(), null)
        entity.components[TransformComponent::class.java]?.apply {
            setPosition(position)
            setQuaternion(rotation)
        }
    }

    /**
     * The anchor's mesh with every vertex pushed [GLOW_OFFSET] along its normal, turned to face the
     * user. [placed] is the occluder already placed at the anchor, used to bring the head into the
     * mesh's own space.
     */
    private fun glowModel(anchor: MeshAnchor, placed: Entity): MeshModel {
        val vertices = anchor.vertices
        val indices = anchor.indices
        val head = placed.convertPositionFrom(ObjectControllerPlacement.headPosition(), null)

        // Vertex normals: the sum of the (area-weighted) normals of the triangles around each vertex.
        val nx = FloatArray(vertices.size)
        val ny = FloatArray(vertices.size)
        val nz = FloatArray(vertices.size)
        for (t in 0 until indices.size / 3) {
            val i0 = indices[3 * t]
            val i1 = indices[3 * t + 1]
            val i2 = indices[3 * t + 2]
            val a = vertices[i0]
            val b = vertices[i1]
            val c = vertices[i2]
            val ux = b.x - a.x
            val uy = b.y - a.y
            val uz = b.z - a.z
            val vx = c.x - a.x
            val vy = c.y - a.y
            val vz = c.z - a.z
            val fx = uy * vz - uz * vy
            val fy = uz * vx - ux * vz
            val fz = ux * vy - uy * vx
            for (i in intArrayOf(i0, i1, i2)) {
                nx[i] += fx
                ny[i] += fy
                nz[i] += fz
            }
        }

        val pushed =
            vertices.mapIndexed { i, v ->
                var x = nx[i]
                var y = ny[i]
                var z = nz[i]
                val length = sqrt(x * x + y * y + z * z)
                if (length < 1e-9f) return@mapIndexed v
                x /= length
                y /= length
                z /= length
                // Scan winding isn't a promise: point the normal to the user's side.
                if (x * (head.x - v.x) + y * (head.y - v.y) + z * (head.z - v.z) < 0f) {
                    x = -x
                    y = -y
                    z = -z
                }
                Vector3(v.x + x * GLOW_OFFSET, v.y + y * GLOW_OFFSET, v.z + z * GLOW_OFFSET)
            }
        return MeshModel(positions = pushed, triangleIndices = indices)
    }
}

private fun MeshAnchor.toMeshModel() = MeshModel(positions = vertices, triangleIndices = indices)

/** At least one triangle: the SDK refuses to build a mesh from less. */
private fun MeshAnchor.hasGeometry() = vertices.isNotEmpty() && indices.size >= 3

private fun MeshAnchor.bounds() =
    BoundingBox(
        center = Vector3.ZERO,
        halfExtent =
            Vector3(boundingBoxSize.x * 0.5f, boundingBoxSize.y * 0.5f, boundingBoxSize.z * 0.5f),
    )
