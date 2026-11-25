package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.DataProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.sqrt

/** Gap between the bottom of the focused shape and the top of its controller panel (m). */
internal const val CONTROLLER_GAP_BELOW = 0.02f

/** How far the controller sits from the shape's centre toward the user (m), so it is in front. */
internal const val CONTROLLER_FORWARD = 0.15f

/** How often the controller checks whether its side of the shape is hidden (s). */
private const val SIDE_CHECK_S = 0.15f

/** How long the spot below must stay clear before a controller moved above goes back down (s). */
private const val BACK_BELOW_AFTER_S = 1f

/**
 * Frames the controller panel waits after its content's layout before it shows: the new size reaches
 * the system's panel a frame or so after Compose measures it.
 */
private const val SETTLE_FRAMES = 2

/**
 * How much the controller tilts back toward the head, as a fraction of the full angle up to it
 * (0 = upright, 1 = a full billboard), and at most [CONTROLLER_MAX_TILT_DEG]. It sits below eye
 * level, so upright it reads foreshortened; a partial tilt opens it up without lying it flat.
 */
internal const val CONTROLLER_TILT_FRACTION = 0.5f
internal const val CONTROLLER_MAX_TILT_DEG = 20f

/** Where the head is assumed to be when HMD tracking has no data: standing at the Stage origin. */
private val FALLBACK_HEAD = Vector3(0f, 1.6f, 0f)

/**
 * Keeps the single controller panel under the focused SoundShape, nudged toward the user and turned
 * to face them — around Y fully, and tilted back toward their head only partly
 * ([CONTROLLER_TILT_FRACTION]) — and hides it when nothing is focused. Called every frame by
 * [SoundShapeSystem].
 *
 * It sits below the shape, unless something — another shape, or the room — would hide it there
 * from the user ([LineOfSight]) and the spot above is clear: then it moves above, and comes back
 * down once below has been clear for [BACK_BELOW_AFTER_S].
 *
 * The panel is placed by its centre, half its height lower than its top edge should be. Not with
 * `Alignment.TOP_CENTER`: on the headset the system ignores that alignment the first time or two a
 * panel is shown (it centres it, so it opens half a panel too high) and only applies it after a
 * redraw.
 *
 * The rotation is written here on purpose, not left to a `LookAtComponent`: LookAt turns the panel
 * only where it is drawn, so its tap area stayed facing the original direction and the buttons
 * stopped responding once the user walked around. Setting the transform moves both together.
 */
internal object ObjectControllerPlacement {
    /** The controller panel entity, set by [FullSpaceStage]. */
    var panel: Entity? = null

    /** The head pose source, started and stopped by [FullSpaceStage]. */
    var head: HMDTrackingProvider? = null

    /**
     * What the panel's content last laid out: its shape, and whether as the Moving chip. Set from
     * Compose by [laidOut]; null while the panel has no content.
     */
    @Volatile private var laidOutAs: Pair<SoundShape, Boolean>? = null

    /** Frames since [laidOutAs] last changed, up to [SETTLE_FRAMES]. */
    @Volatile private var settledFrames = 0

    /** The panel's height and width from its last layout (m). */
    @Volatile private var laidOutHeight = 0f
    @Volatile private var laidOutWidth = 0f

    /** Whether the controller sits above the shape (something hid it below), and for which shape. */
    private var above = false
    private var sideFor: SoundShape? = null
    private var sinceSideCheck = 0f
    private var belowClearFor = 0f

    /**
     * The panel's last measured height, as the controller (false) and as the Moving chip (true).
     * The same for every shape, so once known the panel can show for a new shape before its content
     * reports a layout — which, while the panel is hidden, the system sometimes never runs.
     */
    private val knownHeight = java.util.concurrent.ConcurrentHashMap<Boolean, Float>()
    private val knownWidth = java.util.concurrent.ConcurrentHashMap<Boolean, Float>()

    /** The forms (Moving chip or not) whose first layout has already settled. */
    private val settledForms = mutableSetOf<Boolean>()

    /**
     * The panel's content finished a layout for [shape] (as the Moving chip if [grabbing]), [width]
     * × [height] m. Until then (or until a height for that form is known) the panel stays hidden, since
     * its height is needed to place it.
     */
    fun laidOut(shape: SoundShape, grabbing: Boolean, width: Float, height: Float) {
        laidOutHeight = height
        laidOutWidth = width
        knownHeight[grabbing] = height
        knownWidth[grabbing] = width
        val key = shape to grabbing
        if (key != laidOutAs) {
            laidOutAs = key
            settledFrames = 0
        }
    }

    /** The panel's content for [shape] / [grabbing] left the composition. */
    fun contentGone(shape: SoundShape, grabbing: Boolean) {
        if (laidOutAs == (shape to grabbing)) laidOutAs = null
    }

    fun update(dt: Float) {
        val panel = panel ?: return
        val shape = SoundPlayground.focused
        val grabbing = SoundPlayground.isGrabbing
        val laidOutNow = shape != null && laidOutAs == (shape to grabbing)
        if (laidOutNow && settledFrames < SETTLE_FRAMES) settledFrames++
        if (laidOutNow && settledFrames >= SETTLE_FRAMES) settledForms += grabbing
        // Its own layout, settled — or, while that hasn't come, the height it had last time. Don't
        // wait for the layout alone: a hidden panel may never get one, and would never show.
        val height = if (laidOutNow) laidOutHeight else knownHeight[grabbing]
        val width = (if (laidOutNow) laidOutWidth else knownWidth[grabbing]) ?: 0f
        // Only the very first layout of each form waits to settle; after that its size is known.
        val ready =
            shape != null && height != null && (!laidOutNow || grabbing in settledForms)
        val visible = ready && !SoundPlayground.showingInstructions && !ExitPrompt.asking
        if (panel.enabled != visible) panel.enabled = visible
        // Placed even while hidden, so it is already in the right spot the frame it shows.
        if (shape == null || height == null) return

        // The shape's visual centre, in the container's (Stage) space.
        val center = shape.visualCenterInContainer() ?: return
        val head = headPosition()

        // Horizontal direction from the shape toward the user.
        var dx = head.x - center.x
        var dz = head.z - center.z
        val length = sqrt(dx * dx + dz * dz)
        if (length > 1e-3f) {
            dx /= length
            dz /= length
        } else {
            dx = 0f
            dz = 1f
        }

        // The panel's centre: its top edge CONTROLLER_GAP_BELOW under the shape — or, above it,
        // its bottom edge that far over the shape.
        val offset = shape.currentHalfHeight() + CONTROLLER_GAP_BELOW + height / 2
        fun anchorAt(up: Boolean) =
            Vector3(
                center.x + dx * CONTROLLER_FORWARD,
                if (up) center.y + offset else center.y - offset,
                center.z + dz * CONTROLLER_FORWARD,
            )
        chooseSide(shape, head, { anchorAt(it) }, width / 2, height / 2, dt)
        val anchor = anchorAt(above)
        val local = panel.getParent()?.convertPositionFrom(anchor, null) ?: anchor

        // Face the head: a panel's front is +Z, so turn +Z toward the head around Y, then tilt it
        // back part of the way up to the head. EulerAngles applies yaw first, then pitch around
        // the panel's own X; a negative pitch raises the front.
        val toHeadX = head.x - anchor.x
        val toHeadZ = head.z - anchor.z
        val yaw = atan2(toHeadX, toHeadZ)
        val across = sqrt(toHeadX * toHeadX + toHeadZ * toHeadZ)
        val elevation = Math.toDegrees(atan2(head.y - anchor.y, across).toDouble()).toFloat()
        val tilt =
            (elevation * CONTROLLER_TILT_FRACTION)
                .coerceIn(-CONTROLLER_MAX_TILT_DEG, CONTROLLER_MAX_TILT_DEG)
        panel.components[TransformComponent::class.java]
            ?.setPosition(local)
            ?.setEulerAngles(EulerAngles(-tilt, Math.toDegrees(yaw.toDouble()).toFloat(), 0f))
    }

    /**
     * Keeps [above] up to date for [shape]: below by default; above while below is hidden and above
     * isn't; back below once below has been clear for [BACK_BELOW_AFTER_S]. A new focus starts
     * below and is checked straight away, so the panel doesn't open on the hidden side.
     */
    private fun chooseSide(
        shape: SoundShape,
        head: Vector3,
        anchorAt: (Boolean) -> Vector3,
        halfWidth: Float,
        halfHeight: Float,
        dt: Float,
    ) {
        if (shape !== sideFor) {
            sideFor = shape
            above = false
            belowClearFor = 0f
            sinceSideCheck = SIDE_CHECK_S
        } else {
            sinceSideCheck += dt
        }
        if (sinceSideCheck < SIDE_CHECK_S) return
        val elapsed = sinceSideCheck
        sinceSideCheck = 0f
        fun hidden(up: Boolean) =
            LineOfSight.panelHidden(head, anchorAt(up), halfWidth, halfHeight, ignore = shape)
        if (!above) {
            if (hidden(false) && !hidden(true)) {
                above = true
                belowClearFor = 0f
            }
        } else if (!hidden(false)) {
            belowClearFor += elapsed
            if (belowClearFor >= BACK_BELOW_AFTER_S) above = false
        } else {
            belowClearFor = 0f
        }
    }

    /**
     * Where the user is and which way they face, flattened to the floor — the frame the scene and
     * the instructions are laid out in. Set when the Stage opens ([awaitUserFrame]); straight ahead
     * of the Stage origin until then.
     */
    data class UserFrame(val head: Vector3, val forwardX: Float, val forwardZ: Float, val tracked: Boolean)

    private val untracked = UserFrame(Vector3(0f, 0f, 0f), 0f, -1f, tracked = false)

    /** The user's frame when the playground opened; falls back when tracking has no data. */
    var launchFrame: UserFrame = untracked
        private set

    /**
     * Waits (up to [timeoutMs]) for head tracking, then records and returns the user's frame. The
     * Stage's own origin can't be trusted to be at the user, facing their way — on the headset it
     * isn't — so the scene is laid out from this instead.
     */
    suspend fun awaitUserFrame(timeoutMs: Long = 3000): UserFrame {
        var waited = 0L
        while (waited < timeoutMs) {
            userFrame()?.let {
                launchFrame = it
                return it
            }
            delay(50)
            waited += 50
        }
        launchFrame = untracked
        return untracked
    }

    /** Sets [entity]'s container-space [position] and turns it to [frame]'s facing (upright). */
    fun place(entity: Entity, position: Vector3, frame: UserFrame) {
        val local = entity.getParent()?.convertPositionFrom(position, null) ?: position
        entity.components[TransformComponent::class.java]
            ?.setPosition(local)
            ?.setEulerAngles(EulerAngles(0f, frame.yawDegrees(), 0f))
    }

    /**
     * Yaw that turns an entity to face back along [UserFrame.forwardX]/[UserFrame.forwardZ]: a
     * panel's front (+Z) toward the user, and a scene's −Z (its "ahead") away from them.
     */
    private fun UserFrame.yawDegrees(): Float =
        Math.toDegrees(atan2(-forwardX, -forwardZ).toDouble()).toFloat()

    /** The user's frame right now, or null while head tracking has no data. */
    internal fun userFrame(): UserFrame? {
        val pose = head?.takeIf { it.state == DataProvider.State.STARTED }?.latestData?.hmdPose
        val p = pose?.position ?: return null
        if (p.x == 0f && p.y == 0f && p.z == 0f) return null
        // Gaze direction: the head's −Z, flattened to the floor so things stay upright.
        val q = pose.rotation
        var dx = -2f * (q.x * q.z + q.w * q.y)
        var dz = -(1f - 2f * (q.x * q.x + q.y * q.y))
        val length = sqrt(dx * dx + dz * dz)
        if (length > 1e-3f) {
            dx /= length
            dz /= length
        } else {
            dx = 0f
            dz = -1f
        }
        return UserFrame(p, dx, dz, tracked = true)
    }

    /** The HMD position in the Stage's space, or [FALLBACK_HEAD] while tracking has no data. */
    internal fun headPosition(): Vector3 {
        val provider = head ?: return FALLBACK_HEAD
        if (provider.state != DataProvider.State.STARTED) return FALLBACK_HEAD
        val p = provider.latestData.hmdPose.position
        return if (p.x == 0f && p.y == 0f && p.z == 0f) FALLBACK_HEAD else p
    }
}
