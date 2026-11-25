package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture

/** Any SoundShape, or any child of one. */
private val soundShapeTarget = TargetEntity.any { it.soundShape() != null }

/**
 * Tap and drag on the SoundShapes, and a tap on empty space.
 *
 * These are system gestures, so the same code covers the controller ray, gaze + pinch and direct
 * (near) pinch with the hand. A hit needs an `InteractableComponent` plus a `CollisionComponent`;
 * [FullSpaceStage] adds both to every shape and to the invisible [backdrop].
 *
 * - Tap a shape: the first tap focuses it (its controller panel shows), a tap on the focused shape
 *   toggles its sound. See [SoundPlayground.tap].
 * - Drag a shape: focuses it and moves it; its panel collapses to the Moving chip meanwhile.
 * - Tap the [backdrop] (nothing else was hit): clears the focus. The system reports no "missed"
 *   taps, so the backdrop — invisible walls around the user — is what catches them.
 *
 * One `pointerInput` per detector — several detectors in one block block each other. The system tells
 * a tap from a drag: a pinch-and-release taps, a pinch-and-move drags. Size is not a gesture any
 * more: it follows the volume set on the panel.
 *
 * Every gesture is ignored while [SoundPlayground.showingInstructions] — the panel comes first.
 * Each finished change saves the playground, so the next launch restores it.
 *
 * [pxToMeters] converts the drag delta (view pixels, +Y down) to meters, applied in container space,
 * so it works however the scene is turned.
 */
internal fun Modifier.soundShapeGestures(
    context: Context,
    backdrop: Entity?,
    pxToMeters: (Float) -> Float,
): Modifier =
    this.pointerInput(backdrop) {
            val target = TargetEntity.any { it.soundShape() != null || it === backdrop }
            detectSpatialTapGesture(context, target) { value ->
                if (SoundPlayground.showingInstructions || ExitPrompt.asking) return@detectSpatialTapGesture
                val shape = value.targetEntity?.soundShape()
                if (shape != null) SoundPlayground.tap(shape) else SoundPlayground.tapEmptySpace()
            }
        }
        .pointerInput(Unit) {
            detectSpatialDragGesture(
                context,
                soundShapeTarget,
                onDragStart = { _, value ->
                    val shape = value.targetEntity?.soundShape()
                    if (!SoundPlayground.showingInstructions && !ExitPrompt.asking && shape != null) {
                        SoundPlayground.grabStarted(shape)
                    }
                },
                onDragEnd = { if (SoundPlayground.isGrabbing) SoundPlayground.grabEnded() },
                onDragCancel = { if (SoundPlayground.isGrabbing) SoundPlayground.grabEnded() },
            ) { value ->
                if (SoundPlayground.showingInstructions || ExitPrompt.asking) return@detectSpatialDragGesture
                val shape = value.targetEntity?.soundShape() ?: return@detectSpatialDragGesture
                val transform =
                    shape.entity.components[TransformComponent::class.java]
                        ?: return@detectSpatialDragGesture
                // The drag delta is in the view's (container) axes; the scene may be turned to face
                // the user, so move in container space and convert back to the parent's.
                val parent = shape.entity.getParent() ?: return@detectSpatialDragGesture
                val p = parent.convertPositionTo(transform.position, null)
                val d = value.dragAmount
                val moved =
                    Vector3(p.x + pxToMeters(d.x), p.y - pxToMeters(d.y), p.z + pxToMeters(d.z))
                transform.setPosition(parent.convertPositionFrom(moved, null))
            }
        }
