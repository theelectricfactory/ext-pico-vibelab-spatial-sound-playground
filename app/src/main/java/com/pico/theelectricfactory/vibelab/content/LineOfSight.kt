package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.mesh.MeshAnchor
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * How far behind a panel a room surface still counts as hiding it (m): a wall a few centimetres
 * behind the panel would cut into it, or fight with it for depth.
 */
private const val ROOM_MARGIN_BEHIND = 0.1f

/** Same for a SoundShape (m): a shape just behind the panel still pokes through it. */
private const val SHAPE_MARGIN_BEHIND = 0.05f

/** Fraction of the panel's half size where the edge rays aim, so they don't graze its neighbours. */
private const val EDGE_INSET = 0.9f

/**
 * "Is anything between the user's head and this panel?" — the SoundShapes and the scanned room.
 *
 * The room is tested by hand against the triangles [RoomOcclusion] already holds ([RoomGeometry]),
 * not with physics colliders: colliders on the room could catch the taps meant for the shapes and
 * for the backdrop. Each scanned piece is skipped by its bounding box first, so only the few pieces
 * a ray actually crosses get their triangles tested.
 *
 * The shapes are spheres ([SoundShape.currentRadius]) projected onto the panel's plane, so even a
 * small shape between the sample rays is caught.
 *
 * Panels are treated as upright rectangles facing the head horizontally (the controller's small
 * tilt is ignored). Coordinates are the container's (Stage) space.
 */
internal object LineOfSight {
    /**
     * Whether something hides any part of a panel centred at [center], [halfWidth] × [halfHeight] m,
     * seen from [head]. [ignore] is left out — the focused shape, which sits behind its controller.
     */
    fun panelHidden(
        head: Vector3,
        center: Vector3,
        halfWidth: Float,
        halfHeight: Float,
        ignore: SoundShape? = null,
    ): Boolean {
        // The panel's frame: forward from the head (horizontal), right, and world up.
        var fx = center.x - head.x
        var fz = center.z - head.z
        val across = sqrt(fx * fx + fz * fz)
        if (across < 1e-3f) return false
        fx /= across
        fz /= across
        val rx = -fz
        val rz = fx

        if (shapeInTheWay(head, center, fx, fz, rx, rz, across, halfWidth, halfHeight, ignore)) {
            return true
        }

        val room = RoomGeometry.pieces
        if (room.isEmpty()) return false
        for (sx in -1..1) for (sy in -1..1) {
            val ox = sx * halfWidth * EDGE_INSET
            val oy = sy * halfHeight * EDGE_INSET
            val tx = center.x + rx * ox
            val ty = center.y + oy
            val tz = center.z + rz * ox
            if (roomCrosses(head, tx, ty, tz, room)) return true
        }
        return false
    }

    private fun shapeInTheWay(
        head: Vector3,
        center: Vector3,
        fx: Float,
        fz: Float,
        rx: Float,
        rz: Float,
        panelDepth: Float,
        halfWidth: Float,
        halfHeight: Float,
        ignore: SoundShape?,
    ): Boolean {
        val panelY = center.y - head.y
        for (shape in SoundPlayground.allShapes) {
            if (shape === ignore) continue
            val c = shape.visualCenterInContainer() ?: continue
            val radius = shape.currentRadius()
            val sx = c.x - head.x
            val sy = c.y - head.y
            val sz = c.z - head.z
            val depth = sx * fx + sz * fz
            // Behind the user, or wholly behind the panel.
            if (depth <= 0.05f) continue
            if (depth - radius > panelDepth + SHAPE_MARGIN_BEHIND) continue
            // Where the shape lands on the panel's plane, seen from the head.
            val k = if (depth < panelDepth) panelDepth / depth else 1f
            val x = (sx * rx + sz * rz) * k
            val y = sy * k - panelY
            val r = radius * k
            if (abs(x) < halfWidth + r && abs(y) < halfHeight + r) return true
        }
        return false
    }

    /** Whether the segment from [head] to the target, extended [ROOM_MARGIN_BEHIND], hits the room. */
    private fun roomCrosses(
        head: Vector3,
        tx: Float,
        ty: Float,
        tz: Float,
        room: Collection<RoomGeometry.Piece>,
    ): Boolean {
        var dx = tx - head.x
        var dy = ty - head.y
        var dz = tz - head.z
        val length = sqrt(dx * dx + dy * dy + dz * dz)
        if (length < 1e-4f) return false
        val reach = length + ROOM_MARGIN_BEHIND
        dx /= length
        dy /= length
        dz /= length
        for (piece in room) {
            if (!piece.rayTouchesBox(head.x, head.y, head.z, dx, dy, dz, reach)) continue
            if (piece.rayHits(head.x, head.y, head.z, dx, dy, dz, reach)) return true
        }
        return false
    }
}

/**
 * The scanned room as plain triangles in the container's (Stage) space, kept up to date by
 * [RoomOcclusion] and read by [LineOfSight]. Replaced as a whole on each change, so it can be read
 * from any thread.
 */
internal object RoomGeometry {
    class Piece(
        /** x, y, z of each vertex, already in Stage space. */
        private val positions: FloatArray,
        private val indices: IntArray,
        private val minX: Float,
        private val minY: Float,
        private val minZ: Float,
        private val maxX: Float,
        private val maxY: Float,
        private val maxZ: Float,
    ) {
        /** Slab test: does the ray (unit direction) reach this piece's bounding box within [reach]? */
        fun rayTouchesBox(
            ox: Float, oy: Float, oz: Float,
            dx: Float, dy: Float, dz: Float,
            reach: Float,
        ): Boolean {
            var near = 0f
            var far = reach
            fun slab(o: Float, d: Float, lo: Float, hi: Float): Boolean {
                if (abs(d) < 1e-8f) return o in lo..hi
                var t0 = (lo - o) / d
                var t1 = (hi - o) / d
                if (t0 > t1) t0 = t1.also { t1 = t0 }
                near = max(near, t0)
                far = min(far, t1)
                return near <= far
            }
            return slab(ox, dx, minX, maxX) && slab(oy, dy, minY, maxY) && slab(oz, dz, minZ, maxZ)
        }

        /** Möller–Trumbore against every triangle; true on the first hit within [reach]. */
        fun rayHits(
            ox: Float, oy: Float, oz: Float,
            dx: Float, dy: Float, dz: Float,
            reach: Float,
        ): Boolean {
            val p = positions
            var i = 0
            while (i + 2 < indices.size) {
                val a = indices[i] * 3
                val b = indices[i + 1] * 3
                val c = indices[i + 2] * 3
                i += 3
                val e1x = p[b] - p[a]
                val e1y = p[b + 1] - p[a + 1]
                val e1z = p[b + 2] - p[a + 2]
                val e2x = p[c] - p[a]
                val e2y = p[c + 1] - p[a + 1]
                val e2z = p[c + 2] - p[a + 2]
                val hx = dy * e2z - dz * e2y
                val hy = dz * e2x - dx * e2z
                val hz = dx * e2y - dy * e2x
                val det = e1x * hx + e1y * hy + e1z * hz
                if (abs(det) < 1e-9f) continue
                val inv = 1f / det
                val sx = ox - p[a]
                val sy = oy - p[a + 1]
                val sz = oz - p[a + 2]
                val u = (sx * hx + sy * hy + sz * hz) * inv
                if (u < 0f || u > 1f) continue
                val qx = sy * e1z - sz * e1y
                val qy = sz * e1x - sx * e1z
                val qz = sx * e1y - sy * e1x
                val v = (dx * qx + dy * qy + dz * qz) * inv
                if (v < 0f || u + v > 1f) continue
                val t = (e2x * qx + e2y * qy + e2z * qz) * inv
                if (t > 1e-3f && t < reach) return true
            }
            return false
        }
    }

    @Volatile
    var pieces: Collection<Piece> = emptyList()
        private set

    private val byId = HashMap<UUID, Piece>()

    /** Adds or replaces [anchor]'s piece. Main thread (where [RoomOcclusion] applies its updates). */
    fun put(anchor: MeshAnchor) {
        val vertices = anchor.vertices
        if (vertices.isEmpty()) return remove(anchor.anchorUUID)
        val q = anchor.transform.rotation.toQuat()
        val t = anchor.transform.position
        val positions = FloatArray(vertices.size * 3)
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var maxZ = -Float.MAX_VALUE
        vertices.forEachIndexed { i, v ->
            // v' = v + 2w(q×v) + 2 q×(q×v)
            val cx = 2f * (q.y * v.z - q.z * v.y)
            val cy = 2f * (q.z * v.x - q.x * v.z)
            val cz = 2f * (q.x * v.y - q.y * v.x)
            val x = v.x + q.w * cx + (q.y * cz - q.z * cy) + t.x
            val y = v.y + q.w * cy + (q.z * cx - q.x * cz) + t.y
            val z = v.z + q.w * cz + (q.x * cy - q.y * cx) + t.z
            positions[i * 3] = x
            positions[i * 3 + 1] = y
            positions[i * 3 + 2] = z
            minX = min(minX, x); minY = min(minY, y); minZ = min(minZ, z)
            maxX = max(maxX, x); maxY = max(maxY, y); maxZ = max(maxZ, z)
        }
        byId[anchor.anchorUUID] =
            Piece(positions, anchor.indices.toIntArray(), minX, minY, minZ, maxX, maxY, maxZ)
        pieces = byId.values.toList()
    }

    fun remove(id: UUID) {
        if (byId.remove(id) != null) pieces = byId.values.toList()
    }

    fun clear() {
        byId.clear()
        pieces = emptyList()
    }
}
