package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2

/** How far in front of the user the exit confirmation opens (m). */
private const val EXIT_PROMPT_DISTANCE = 0.9f

/**
 * The "Exit the app?" confirmation, asked by every Exit button before the app closes.
 *
 * While it is up, it is the only thing that can be tapped: the instructions, the Settings toolbar
 * and the shape controller hide, and the shapes ignore gestures. Panels overlapping in depth can
 * take each other's taps, so nothing is left behind it. Cancel brings back what was there.
 */
internal object ExitPrompt {
    /** True while the confirmation is showing. Compose state. */
    var asking by mutableStateOf(false)
        private set

    fun ask() {
        asking = true
    }

    fun cancel() {
        asking = false
    }

    /** Puts [panel] in front of where the user is looking, at eye level, facing them. */
    fun place(panel: Entity) {
        val frame = ObjectControllerPlacement.userFrame() ?: ObjectControllerPlacement.launchFrame
        val head = frame.head
        val at =
            Vector3(
                head.x + frame.forwardX * EXIT_PROMPT_DISTANCE,
                head.y,
                head.z + frame.forwardZ * EXIT_PROMPT_DISTANCE,
            )
        // A panel's front is +Z: turn +Z toward the head around Y.
        val yaw = atan2(head.x - at.x, head.z - at.z)
        val local = panel.getParent()?.convertPositionFrom(at, null) ?: at
        panel.components[TransformComponent::class.java]
            ?.setPosition(local)
            ?.setEulerAngles(EulerAngles(0f, Math.toDegrees(yaw.toDouble()).toFloat(), 0f))
    }
}
