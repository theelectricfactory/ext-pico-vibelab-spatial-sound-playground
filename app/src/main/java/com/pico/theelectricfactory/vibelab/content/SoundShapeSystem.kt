package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.math.Color4
import kotlin.math.PI
import kotlin.math.sin

/**
 * Every frame, for every SoundShape: breathing, size and light intensity for its volume step,
 * colour and light colour for its sound, glow and volume. Then the room glow follows the shapes'
 * lights.
 *
 * This is the only per-frame code in the app. Interaction just writes state on [SoundShape]; nothing
 * here goes through Compose recomposition. Registered by [FullSpaceStage] for as long as it lives.
 */
class SoundShapeSystem : System() {
    private val query = EntityQueryCondition.hasComponent(SoundShapeComponent::class.java)

    override fun update(context: SceneUpdateContext) {
        val dt = context.deltaTime
        ObjectControllerPlacement.update(dt)
        InstructionsPlacement.update(dt)
        SettingsFollow.update(dt)
        val lights = ArrayList<RoomLight>(SOUND_SHAPES.size)
        for (entity in context.scene.queryEntity(query)) {
            val shape = entity.components[SoundShapeComponent::class.java]?.shape ?: continue
            // The size eases toward its volume step instead of jumping.
            val target = scaleForLevel(shape.level)
            shape.levelScale += (target - shape.levelScale) * (LEVEL_SCALE_EASE * dt).coerceAtMost(1f)
            // The colour eases toward the selected sound's colour — a short blend, not a jump.
            shape.color = shape.color.lerpTo(timbreColor(shape.timbre), TIMBRE_COLOR_EASE * dt)
            // And its light toward the sound's light colour.
            shape.lightColor =
                shape.lightColor.lerpTo(timbreLightColor(shape.timbre), TIMBRE_COLOR_EASE * dt)
            shape.applyLight()
            val (factor, pulse) = animate(shape, dt)
            shape.applyScale(factor)
            shape.applyGlow(shape.activity, pulse)
            entity.components[ObjectAudioComponent::class.java]?.volume =
                volumeForLevel(shape.level)
            shape.lightInContainer()?.let { lights += it }
        }
        RoomGlow.update(lights)
    }

    /**
     * Returns (breathing scale factor, glow pulse 0..1). The breathing follows the playing sound's
     * loudness; the pulse rides it — 0 when the shape is smallest, 1 when biggest — scaled by the
     * activity so it fades in and out with it.
     * Activity ramps faster than the audio fade: the sound eases out over [LOOP_FADE_MS], the
     * breathing and glow settle within [LOOP_ANIMATION_RAMP_S].
     */
    private fun animate(shape: SoundShape, dt: Float): Pair<Float, Float> {
        val step = dt / LOOP_ANIMATION_RAMP_S
        shape.activity =
            if (shape.isPlaying) (shape.activity + step).coerceAtMost(1f)
            else (shape.activity - step).coerceAtLeast(0f)

        shape.updatePauses(dt)

        if (shape.activity == 0f) {
            shape.breathTime = 0f
            return 1f to 0f
        }
        // Breathe with the sound: its animation curve (read by the beat clock — no player call),
        // lightly smoothed, mapped to -1..1. A sound without a curve falls back to a steady sine.
        val loudness = shape.envelopeNow()
        val breath =
            if (loudness != null) {
                val k = (dt / ENVELOPE_SMOOTHING_S).coerceAtMost(1f)
                shape.envelope += (loudness - shape.envelope) * k
                shape.envelope * 2f - 1f
            } else {
                shape.breathTime += dt
                sin(2 * PI.toFloat() * shape.breathTime / BREATH_PERIOD_S)
            }
        val pulse = shape.activity * (breath + 1f) / 2f
        return (1f + BREATH_AMPLITUDE * shape.activity * breath) to pulse
    }
}

/** Moves [t] (clamped to 0..1) of the way toward [target]; snaps when close enough. */
private fun Color4.lerpTo(target: Color4, t: Float): Color4 {
    val k = t.coerceIn(0f, 1f)
    val r = red + (target.red - red) * k
    val g = green + (target.green - green) * k
    val b = blue + (target.blue - blue) * k
    val close =
        kotlin.math.abs(target.red - r) < 0.002f &&
            kotlin.math.abs(target.green - g) < 0.002f &&
            kotlin.math.abs(target.blue - b) < 0.002f
    return if (close) target else Color4(r, g, b, alpha)
}
