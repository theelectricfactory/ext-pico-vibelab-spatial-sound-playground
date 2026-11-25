package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.exp

/** How far in front of the user the Settings toolbar floats (m). */
private const val SETTINGS_DISTANCE = 1.3f

/** How far below eye level it sits (m): low enough to stay out of the way, high enough to reach. */
private const val SETTINGS_DROP = -0.25f

/**
 * How lazily it follows the gaze (s): the time to cover about two thirds of the way to where it
 * should be. Higher = more delay.
 */
private const val SETTINGS_FOLLOW_TIME_S = 0.35f

/**
 * Keeps the Settings toolbar centred in front of the user and a little below their eyes, trailing
 * their gaze with a soft delay, upright (yaw only) and facing them. Hidden while the instructions
 * are up. Called every frame by [SoundShapeSystem].
 *
 * Like [ObjectControllerPlacement], the transform is written here rather than left to a
 * `LookAtComponent`, so the tap area turns with what is drawn.
 */
internal object SettingsFollow {
    /** The Settings panel entity, set by [FullSpaceStage]. */
    var panel: Entity? = null

    /** Where it is now, in the container's (Stage) space; null until shown, so it appears in place. */
    private var position: Vector3? = null

    fun update(dt: Float) {
        val panel = panel ?: return
        // Hidden while the instructions are up: they carry their own language and Exit buttons, and
        // the toolbar could otherwise sit behind that panel and take its taps.
        val visible = !SoundPlayground.showingInstructions && !ExitPrompt.asking
        if (panel.enabled != visible) panel.enabled = visible
        if (!visible) {
            position = null
            return
        }

        val frame = ObjectControllerPlacement.userFrame() ?: ObjectControllerPlacement.launchFrame
        val head = frame.head
        val target =
            Vector3(
                head.x + frame.forwardX * SETTINGS_DISTANCE,
                head.y - SETTINGS_DROP,
                head.z + frame.forwardZ * SETTINGS_DISTANCE,
            )

        val current = position
        val next =
            if (current == null) {
                target
            } else {
                val k = 1f - exp(-dt / SETTINGS_FOLLOW_TIME_S)
                Vector3(
                    current.x + (target.x - current.x) * k,
                    current.y + (target.y - current.y) * k,
                    current.z + (target.z - current.z) * k,
                )
            }
        position = next

        // Face the head: a panel's front is +Z, so turn +Z toward the head around Y.
        val yaw = atan2(head.x - next.x, head.z - next.z)
        val local = panel.getParent()?.convertPositionFrom(next, null) ?: next
        panel.components[TransformComponent::class.java]
            ?.setPosition(local)
            ?.setEulerAngles(EulerAngles(0f, Math.toDegrees(yaw.toDouble()).toFloat(), 0f))
    }
}
