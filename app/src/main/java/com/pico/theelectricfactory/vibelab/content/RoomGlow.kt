package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Color3
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

/**
 * The scene node that carries the room glow material: a hidden helper authored in the Spatial
 * Editor, like [OCCLUSION_PROBE_NODE]. Its Shader Graph material lights the room mesh around each
 * orb; [RoomOcclusion] puts it on a copy of the mesh, and [RoomGlow] feeds it the orbs' lights.
 */
internal const val ROOM_GLOW_PROBE_NODE = "RoomGlowProbe"

/** How many orb lights the room glow material takes: its `Light0…` to `Light4…` inputs. */
private const val ROOM_GLOW_LIGHTS = 5

/**
 * How bright the room gets for a light at [LIGHT_INTENSITY_ON]. The glow is added to the passthrough,
 * so 1 would paint the wall right next to an orb in its full colour.
 */
private const val ROOM_GLOW_GAIN = 1.0f

/**
 * The glow's reach as a fraction of the light's attenuation radius: smaller keeps it a tight pool
 * of light near each orb instead of a faint wash across the room.
 */
private const val ROOM_GLOW_RADIUS_SCALE = 0.35f

/** A shape's `PointLight` as it is now, in the container's (Stage) space. */
internal data class RoomLight(
    val position: Vector3,
    val color: Color4,
    val intensity: Float,
    val radius: Float,
)

/**
 * The orbs' light on the real room. The `PointLight`s themselves can't light the room: a light
 * reaches every lit material, so a mesh that received them would also take the directional light and
 * tint the whole room. Instead the room mesh gets an additive, unlit material that adds each orb's
 * colour around it, fading to nothing at the light's attenuation radius — following the lights
 * exactly as [SoundShape] drives them, never changing them.
 *
 * [update] runs every frame from [SoundShapeSystem]; it only writes material parameters.
 */
internal object RoomGlow {
    /**
     * The glow material, set by [FullSpaceStage]; null without [ROOM_GLOW_PROBE_NODE], or when the
     * material authored there doesn't take the `Light…` inputs (then it is applied as it is).
     */
    var material: ShaderGraphMaterial? = null
        set(value) {
            // Setting a parameter the graph doesn't declare throws, so only drive a matching graph.
            val names = value?.getParameterNames()?.toSet().orEmpty()
            val needed =
                (0 until ROOM_GLOW_LIGHTS).flatMap {
                    listOf("Light${it}Position", "Light${it}Color", "Light${it}InvRadius")
                }
            field = value?.takeIf { names.containsAll(needed) }
        }

    fun update(lights: List<RoomLight>) {
        val material = material ?: return
        for (i in 0 until ROOM_GLOW_LIGHTS) {
            val light = lights.getOrNull(i)
            if (light == null || light.radius <= 0f) {
                material.setParameter("Light${i}Color", Color3(0f, 0f, 0f))
                continue
            }
            val k = ROOM_GLOW_GAIN * light.intensity / LIGHT_INTENSITY_ON
            material.setParameter("Light${i}Position", light.position)
            material.setParameter(
                "Light${i}Color",
                Color3(light.color.red * k, light.color.green * k, light.color.blue * k),
            )
            material.setParameter("Light${i}InvRadius", 1f / (light.radius * ROOM_GLOW_RADIUS_SCALE))
        }
    }
}
