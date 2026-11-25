package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.Vector3
import kotlin.math.exp

/** The closest the instructions come to the user to stay clear of what's in front (m). */
private const val INSTRUCTIONS_MIN_DISTANCE = 0.5f

/** Step between the distances tried when looking for a clear spot (m). */
private const val DISTANCE_STEP = 0.05f

/** How often the spot is checked again while the panel is up (s): the room scan keeps growing. */
private const val RECHECK_S = 0.25f

/** How lazily the panel glides closer once something new is found in front (s). */
private const val APPROACH_TIME_S = 0.3f

/** Half size assumed until the panel reports its layout (m). */
private const val FALLBACK_HALF_WIDTH = 0.45f
private const val FALLBACK_HALF_HEIGHT = 0.3f

/**
 * Puts the instructions panel in front of the user — never behind a SoundShape or the room.
 *
 * It opens up to its usual distance, but no farther than the first spot where [LineOfSight] sees
 * nothing between the head and the panel; at worst [INSTRUCTIONS_MIN_DISTANCE] away. While it is
 * up the spot is checked again every [RECHECK_S], because the room mesh arrives bit by bit, and the
 * panel glides closer if needed. It only ever comes closer, never back out, so it doesn't wander.
 *
 * [show] when it opens; [update] every frame from [SoundShapeSystem].
 */
internal object InstructionsPlacement {
    /** The panel's half size from its last layout (m), set from Compose by [laidOut]. */
    @Volatile private var halfWidth = FALLBACK_HALF_WIDTH
    @Volatile private var halfHeight = FALLBACK_HALF_HEIGHT

    @Volatile private var panel: Entity? = null
    @Volatile private var frame: ObjectControllerPlacement.UserFrame? = null
    @Volatile private var height = 0f
    @Volatile private var maxDistance = 0f
    @Volatile private var distance = 0f
    @Volatile private var target = 0f
    private var sinceCheck = 0f

    fun laidOut(width: Float, height: Float) {
        halfWidth = width / 2
        halfHeight = height / 2
    }

    /** Opens [entity] in front of where the user looks now, up to [distance] m, at [height]. */
    fun show(entity: Entity, distance: Float, height: Float) {
        val frame = ObjectControllerPlacement.userFrame() ?: ObjectControllerPlacement.launchFrame
        this.frame = frame
        this.height = height
        maxDistance = distance
        val clear = clearDistance(frame)
        this.distance = clear
        target = clear
        sinceCheck = 0f
        panel = entity
        place(entity, frame, clear)
    }

    fun hide() {
        panel = null
    }

    fun update(dt: Float) {
        val panel = panel ?: return
        val frame = frame ?: return
        sinceCheck += dt
        if (sinceCheck >= RECHECK_S) {
            sinceCheck = 0f
            val clear = clearDistance(frame)
            if (clear < target) target = clear
        }
        if (distance > target) {
            val k = 1f - exp(-dt / APPROACH_TIME_S)
            distance = if (distance - target < 0.005f) target else distance + (target - distance) * k
            place(panel, frame, distance)
        }
    }

    /** The farthest distance, up to [maxDistance], where nothing hides the panel. */
    private fun clearDistance(frame: ObjectControllerPlacement.UserFrame): Float {
        val head = ObjectControllerPlacement.headPosition()
        var d = maxDistance
        while (d > INSTRUCTIONS_MIN_DISTANCE) {
            if (!LineOfSight.panelHidden(head, centerAt(frame, d), halfWidth, halfHeight)) return d
            d -= DISTANCE_STEP
        }
        return INSTRUCTIONS_MIN_DISTANCE
    }

    private fun centerAt(frame: ObjectControllerPlacement.UserFrame, d: Float) =
        Vector3(frame.head.x + frame.forwardX * d, height, frame.head.z + frame.forwardZ * d)

    private fun place(entity: Entity, frame: ObjectControllerPlacement.UserFrame, d: Float) =
        ObjectControllerPlacement.place(entity, centerAt(frame, d), frame)
}
