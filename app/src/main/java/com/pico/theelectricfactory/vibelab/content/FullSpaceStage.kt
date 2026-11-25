package com.pico.theelectricfactory.vibelab.content

import android.content.res.AssetManager
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.dsl.registerSystem
import com.pico.spatial.ui.foundation.dsl.unregisterSystem
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val TAG = "FullSpaceStage"

/**
 * The playground: the Editor scene with its six SoundShapes, life-size in the room.
 *
 * The scene is laid out from the user's real head pose when the playground opens — not from the
 * Stage's origin, which on the headset is not reliably at the user nor facing their way. Its root
 * sits [SCENE_DISTANCE] ahead of where they face, at [SCENE_HEIGHT] above the floor, turned so the
 * Editor's −Z points away from them; the shapes keep their authored offsets around that point.
 *
 * It opens with the [InstructionsPanel] in front of the user; the shapes ignore gestures until its
 * "Start playing", then the panel hides. The Settings info button brings it back, in the same spot.
 *
 * A tap or grab focuses a shape and shows the [ObjectControllerPanel] under it — one panel, moved to
 * whichever shape has the focus by [ObjectControllerPlacement]. An invisible [createBackdrop] room
 * catches taps on empty space, which clear the focus.
 *
 * The SoundShapes go to [SoundPlayground] so the Settings panel can reach them, and
 * [SoundShapeSystem] animates them every frame. Gestures are in [soundShapeGestures].
 */
@Composable
fun FullSpaceStage() {
    val density = LocalDensity.current
    val converter = LocalPhysicalLengthConverter.current
    val pxToMeters: (Float) -> Float = { px ->
        with(density) { converter.dpToLength(px.toDp(), LengthUnit.Meters) }
    }

    DisposableEffect(Unit) {
        registerSystem<SoundShapeSystem>()
        onDispose { unregisterSystem<SoundShapeSystem>() }
    }

    // Every time the playground opens, it opens on the instructions — even in a reused process.
    DisposableEffect(Unit) {
        SoundPlayground.showInstructions()
        onDispose {}
    }

    val appContext = LocalContext.current.applicationContext
    var shapes by remember { mutableStateOf<List<SoundShape>>(emptyList()) }
    var roomOcclusion by remember { mutableStateOf<RoomOcclusion?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            SoundPlayground.detach()
            shapes.forEach { it.release() }
            RoomGlow.material = null
            roomOcclusion?.stop()
        }
    }

    // The room's mesh starts once the user allows the room's data — at once if they already have,
    // or the moment they answer the permission prompt.
    LaunchedEffect(roomOcclusion, RoomPermission.allowed) {
        if (RoomPermission.allowed) roomOcclusion?.start()
    }

    // Keeps the pulses on the shared beat clock, off the main thread; stops with the Stage.
    LaunchedEffect(shapes) {
        if (shapes.isNotEmpty()) runBeatSync(shapes)
    }

    // The instructions panel is an entity in the Stage, shown while the playground asks for it —
    // each time in front of where the user is looking, so the info button brings it to them.
    var instructions by remember { mutableStateOf<Entity?>(null) }
    // Hidden while the exit confirmation is up; Cancel brings it back in front of the user.
    LaunchedEffect(instructions, SoundPlayground.showingInstructions, ExitPrompt.asking) {
        val panel = instructions ?: return@LaunchedEffect
        if (ExitPrompt.asking) {
            panel.enabled = false
            return@LaunchedEffect
        }
        if (SoundPlayground.showingInstructions) {
            // Same height as the scene, so the two line up whoever the user is — and closer if a
            // shape or the room would hide it (InstructionsPlacement).
            InstructionsPlacement.show(panel, INSTRUCTIONS_DISTANCE, SCENE_HEIGHT)
        } else {
            InstructionsPlacement.hide()
        }
        panel.enabled = SoundPlayground.showingInstructions
    }

    // Head pose, so the focused shape's controller sits on the user's side of it.
    DisposableEffect(Unit) {
        val head = HMDTrackingProvider()
        head.start()
        ObjectControllerPlacement.head = head
        onDispose {
            ObjectControllerPlacement.head = null
            ObjectControllerPlacement.panel = null
            InstructionsPlacement.hide()
            SettingsFollow.panel = null
            head.stop()
        }
    }

    var backdrop by remember { mutableStateOf<Entity?>(null) }
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    // Exit, on the instructions and on the Settings toolbar. The Stage is the app's only container:
    // closing it ends the app.
    val quit: () -> Unit = { scope.launch(Dispatchers.Main.immediate) { navigator.closeStage() } }

    // The exit confirmation: shown in front of the user each time an Exit button asks.
    var exitPrompt by remember { mutableStateOf<Entity?>(null) }
    LaunchedEffect(exitPrompt, ExitPrompt.asking) {
        val panel = exitPrompt ?: return@LaunchedEffect
        if (ExitPrompt.asking) ExitPrompt.place(panel)
        panel.enabled = ExitPrompt.asking
    }
    DisposableEffect(Unit) {
        ExitPrompt.cancel()
        onDispose { ExitPrompt.cancel() }
    }

    SpatialView(
        modifier = Modifier.soundShapeGestures(LocalContext.current, backdrop, pxToMeters),
        initial = { content, attachments ->
            // One controller panel, moved to whichever shape has the focus and turned to face the
            // user every frame by ObjectControllerPlacement.
            attachments.entity(id = CONTROLLER_PANEL_ID)?.apply {
                enabled = false
                content.addEntity(this)
                ObjectControllerPlacement.panel = this
            }
            // The Settings toolbar, trailing the user's gaze every frame (SettingsFollow).
            attachments.entity(id = SETTINGS_PANEL_ID)?.apply {
                enabled = false
                content.addEntity(this)
                SettingsFollow.panel = this
            }

            // The exit confirmation, placed and shown by the effect above.
            attachments.entity(id = EXIT_PROMPT_ID)?.apply {
                enabled = false
                content.addEntity(this)
                exitPrompt = this
            }

            backdrop = createBackdrop().also { content.addEntity(it) }

            // Lay everything out from the user's real head pose: where they stand and the way they
            // face when the playground opens. (The Stage's own origin isn't reliably there.)
            val frame = ObjectControllerPlacement.awaitUserFrame()

            // The instructions panel gets placed in front of the user by the effect above.
            attachments.entity(id = INSTRUCTIONS_PANEL_ID)?.apply {
                content.addEntity(this)
                // The ribbons behind it: a child, so they move and hide with the panel. Scaled up
                // because they draw at half resolution — see InstructionsWaves.
                attachments.entity(id = INSTRUCTIONS_WAVES_ID)?.let { waves ->
                    addChild(waves)
                    waves.components[TransformComponent::class.java]
                        ?.setPosition(Vector3(0f, 0f, -WAVES_DEPTH))
                        ?.setScaleVector(Vector3(WAVES_ENTITY_SCALE, WAVES_ENTITY_SCALE, 1f))
                }
                instructions = this
            }

            val scene = loadEditorScene()
            // Hidden until every shape has its own colour, size and light — otherwise it shows the
            // Editor's look for a moment while the sounds load.
            scene.enabled = false
            content.addEntity(scene)
            // SCENE_DISTANCE ahead of the user at SCENE_HEIGHT, turned so the Editor's −Z (ahead)
            // points the way they face.
            ObjectControllerPlacement.place(
                scene,
                Vector3(
                    frame.head.x + frame.forwardX * SCENE_DISTANCE,
                    SCENE_HEIGHT,
                    frame.head.z + frame.forwardZ * SCENE_DISTANCE,
                ),
                frame,
            )

            // Real objects hide the shapes. The material comes from a hidden helper node in the
            // scene, since an occlusion material can only be authored in the Spatial Editor.
            val probe = scene.findEntity(OCCLUSION_PROBE_NODE)
            val occlusionMaterial =
                probe?.components?.get(ModelComponent::class.java)?.materials?.firstOrNull()
            probe?.enabled = false
            // The orbs' light on the room, the same way: a helper node carries the material.
            val glowProbe = scene.findEntity(ROOM_GLOW_PROBE_NODE)
            val glowMaterial =
                glowProbe?.components?.get(ModelComponent::class.java)?.materials?.firstOrNull()
                    as? ShaderGraphMaterial
            glowProbe?.enabled = false
            RoomGlow.material = glowMaterial
            // Started by the effect below, once the user allows the room's data.
            roomOcclusion =
                RoomOcclusion(occlusionMaterial, glowMaterial).also { content.addEntity(it.root) }

            shapes = setUpSoundShapes(scene, appContext.assets)
            SoundPlayground.attach(shapes, PlaygroundStore(appContext))
            shapes.forEach { it.showFinalLook() }
            scene.enabled = true
        },
        attachments = {
            AttachmentPanel(id = INSTRUCTIONS_WAVES_ID) {
                InstructionsWaves(animate = SoundPlayground.showingInstructions)
            }
            AttachmentPanel(id = INSTRUCTIONS_PANEL_ID) {
                // Its size in metres, so InstructionsPlacement knows what has to stay in view.
                val panelDensity = LocalDensity.current
                val panelConverter = LocalPhysicalLengthConverter.current
                Box(
                    Modifier.onGloballyPositioned {
                        if (it.size.width <= 0 || it.size.height <= 0) return@onGloballyPositioned
                        with(panelDensity) {
                            InstructionsPlacement.laidOut(
                                panelConverter.dpToLength(it.size.width.toDp(), LengthUnit.Meters),
                                panelConverter.dpToLength(it.size.height.toDp(), LengthUnit.Meters),
                            )
                        }
                    }
                ) {
                    InstructionsPanel(
                        onStart = SoundPlayground::startPlaying,
                        onToggleLanguage = AppLanguage::toggle,
                        onQuit = ExitPrompt::ask,
                    )
                }
            }
            AttachmentPanel(id = SETTINGS_PANEL_ID) {
                SettingsPanel(
                    onShowInstructions = SoundPlayground::showInstructions,
                    onReset = SoundPlayground::reset,
                    onToggleLanguage = AppLanguage::toggle,
                    onQuit = ExitPrompt::ask,
                )
            }
            AttachmentPanel(id = EXIT_PROMPT_ID) {
                ExitConfirmPanel(onCancel = ExitPrompt::cancel, onExit = quit)
            }
            // Placed by its centre — see ObjectControllerPlacement.
            AttachmentPanel(id = CONTROLLER_PANEL_ID) {
                val shape = SoundPlayground.focused
                val grabbing = SoundPlayground.isGrabbing
                // Keyed so each shape (and the Moving chip) gets a fresh layout node: reusing one
                // across shapes of the same size never fires onGloballyPositioned again, so the
                // panel would never learn it was laid out for the new shape and would stay hidden.
                if (shape != null) key(shape, grabbing) {
                    // The panel shows only once this content is laid out, with its height — see
                    // ObjectControllerPlacement.laidOut.
                    DisposableEffect(shape, grabbing) {
                        onDispose { ObjectControllerPlacement.contentGone(shape, grabbing) }
                    }
                    val panelDensity = LocalDensity.current
                    val panelConverter = LocalPhysicalLengthConverter.current
                    Box(
                        Modifier.onGloballyPositioned {
                            if (it.size.height <= 0) return@onGloballyPositioned
                            val (width, height) =
                                with(panelDensity) {
                                    panelConverter.dpToLength(
                                        it.size.width.toDp(),
                                        LengthUnit.Meters,
                                    ) to
                                        panelConverter.dpToLength(
                                            it.size.height.toDp(),
                                            LengthUnit.Meters,
                                        )
                                }
                            ObjectControllerPlacement.laidOut(shape, grabbing, width, height)
                        }
                    ) {
                        ObjectControllerPanel(shape = shape, isGrabbing = grabbing)
                    }
                }
            }
        },
    )
}

/**
 * Invisible walls, floor and ceiling around the user — a 16 m room centred on the Stage origin.
 *
 * The system reports no tap that misses everything, so these catch them instead: a tap that reaches
 * the backdrop hit nothing else, which is how "tap on empty space" clears the focus. Separate thin
 * slabs rather than one big enclosing shape, because a ray that starts inside a collider doesn't hit
 * it. No model, so nothing is drawn.
 */
private fun createBackdrop(): Entity {
    val half = BACKDROP_HALF_SIZE
    val t = 0.02f
    fun slab(size: Vector3, at: Vector3) = ShapeResource.createBox(size).offsetByTranslation(at)
    val walls =
        listOf(
            slab(Vector3(2 * half, t, 2 * half), Vector3(0f, -t, 0f)), // floor, at the user's feet
            slab(Vector3(2 * half, t, 2 * half), Vector3(0f, BACKDROP_HEIGHT, 0f)), // ceiling
            slab(Vector3(2 * half, BACKDROP_HEIGHT, t), Vector3(0f, BACKDROP_HEIGHT / 2, -half)),
            slab(Vector3(2 * half, BACKDROP_HEIGHT, t), Vector3(0f, BACKDROP_HEIGHT / 2, half)),
            slab(Vector3(t, BACKDROP_HEIGHT, 2 * half), Vector3(-half, BACKDROP_HEIGHT / 2, 0f)),
            slab(Vector3(t, BACKDROP_HEIGHT, 2 * half), Vector3(half, BACKDROP_HEIGHT / 2, 0f)),
        )
    return Entity().apply {
        components.set(
            CollisionComponent(collisionShape = walls, physicsMaterial = PhysicsMaterialResource())
        )
        components.set(InteractableComponent())
    }
}

/**
 * Finds each SoundShape by node name and gives it its sounds, their envelopes (for breathing with
 * the sound) and a collider. Main thread.
 */
private suspend fun setUpSoundShapes(scene: Entity, assets: AssetManager): List<SoundShape> {
    val loaded = coroutineScope {
        SOUND_SHAPES.map { spec ->
                spec.sounds.map { path ->
                    async(Dispatchers.IO) {
                        val resource = AudioResource.load(path, "asset://$path", LoadType.FROM_ASSETS)
                        // Precomputed, a few hundred bytes each — see SoundEnvelope.
                        val envelope =
                            runCatching { SoundEnvelope.forSound(assets, path) }
                                .onFailure { Log.w(TAG, "No envelope for $path; sine breathing", it) }
                                .getOrNull()
                        resource to envelope
                    }
                }
            }
            .map { it.awaitAll() }
    }

    return SOUND_SHAPES.zip(loaded).mapNotNull { (spec, sounds) ->
        val resources = sounds.map { it.first }
        val entity = scene.findEntity(spec.node)
        if (entity == null) {
            Log.w(TAG, "No node '${spec.node}' in the scene — rename it in the Spatial Editor.")
            resources.forEach { it.close() }
            return@mapNotNull null
        }

        // The collider wraps the model's visual bounds, in the entity's own space. Not enabledOnly:
        // the scene is still hidden at this point.
        val bounds = entity.getVisualBounds(entity, recursive = true, enabledOnly = false)
        entity.components.set(
            CollisionComponent(
                collisionShape =
                    listOf(ShapeResource.createBox(bounds.size).offsetByTranslation(bounds.center)),
                physicsMaterial = PhysicsMaterialResource(),
            )
        )
        entity.components.set(InteractableComponent())

        // The audio component must be on the entity before its players are prepared — SoundShape
        // prepares them only while they sound.
        entity.components.set(ObjectAudioComponent(volume = volumeForLevel(DEFAULT_LEVEL)))
        val voices =
            spec.sounds.zip(sounds).map { (path, sound) ->
                val (resource, envelope) = sound
                if (!resource.valid) {
                    Log.e(TAG, "Could not load $path for ${spec.node}")
                    resources.forEach { it.close() }
                    return@mapNotNull null
                }
                Voice(resource, envelope)
            }

        SoundShape(spec, entity, voices).also { entity.components.set(SoundShapeComponent(it)) }
    }
}

/** Height above the floor (m) of the scene's centre and of the instructions panel. */
private const val SCENE_HEIGHT = 1.4f

/** How far in front of the user the scene sits (m): its origin is this far along the Stage's −Z. */
private const val SCENE_DISTANCE = 1f

private const val INSTRUCTIONS_PANEL_ID = "instructions_panel"
private const val INSTRUCTIONS_WAVES_ID = "instructions_waves"
private const val CONTROLLER_PANEL_ID = "object_controller_panel"
private const val SETTINGS_PANEL_ID = "settings_panel"
private const val EXIT_PROMPT_ID = "exit_prompt"

/** The invisible backdrop room: half its width and depth, and its height (m). */
private const val BACKDROP_HALF_SIZE = 8f
private const val BACKDROP_HEIGHT = 6f

/** The instructions panel opens this far in front of the user (m), at [SCENE_HEIGHT]. */
private const val INSTRUCTIONS_DISTANCE = 1f
