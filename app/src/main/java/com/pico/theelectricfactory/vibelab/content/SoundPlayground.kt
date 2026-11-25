package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The playground's shared state.
 *
 * The SoundShapes and every panel live on the Stage ([FullSpaceStage]). The Stage registers its
 * shapes here once they are loaded, and the panels act on them through here. Main thread only.
 *
 * The playground remembers itself: [attach] restores the last configuration from the
 * [PlaygroundStore], and [save] writes it back after every change the user makes. The first launch
 * and Reset use the base layout: each shape where it sits in the Spatial Editor scene, with the
 * sound, volume and on/off set in [SOUND_SHAPES].
 */
object SoundPlayground {
    private var shapes: List<SoundShape> = emptyList()

    /** The loaded shapes, for [LineOfSight]. Empty until [attach]. */
    internal val allShapes: List<SoundShape>
        get() = shapes
    private var store: PlaygroundStore? = null

    /**
     * True while the instructions panel is up — each time the playground (the Stage) opens, and again
     * when the Settings info button asks for it. The shapes stay visible but ignore gestures
     * meanwhile. Compose state.
     *
     * This object lives as long as the process, and Android often keeps the process after the app is
     * closed. So it is reset when the Stage opens, not left to its initial value — otherwise a
     * relaunch in the same process would skip the instructions.
     */
    var showingInstructions by mutableStateOf(true)
        private set

    /** "Start playing" on the instructions panel. */
    fun startPlaying() {
        showingInstructions = false
        // The shapes that are on start sounding again.
        shapes.forEach { it.setHushed(false) }
    }

    /** The info button in Settings — and every time the playground opens. */
    fun showInstructions() {
        showingInstructions = true
        focused = null
        // Everything goes quiet while the instructions are up; each shape keeps its on/off.
        shapes.forEach { it.setHushed(true) }
    }

    /**
     * The SoundShape whose controller panel is showing — at most one. A tap or a grab focuses a
     * shape; focusing another one moves the focus, and a tap on empty space clears it. Compose state.
     */
    var focused by mutableStateOf<SoundShape?>(null)
        private set

    /** True while the focused shape is being dragged: its panel collapses to the Moving chip. */
    var isGrabbing by mutableStateOf(false)
        private set

    /** A tap on a shape: the first one focuses it, a tap on the focused shape toggles its sound. */
    fun tap(shape: SoundShape) {
        if (focused === shape) {
            shape.togglePower()
            save()
        } else {
            focused = shape
        }
    }

    /** A tap that hit no shape. */
    fun tapEmptySpace() {
        focused = null
    }

    fun grabStarted(shape: SoundShape) {
        focused = shape
        isGrabbing = true
    }

    fun grabEnded() {
        isGrabbing = false
        save()
    }

    // The focused shape's controller panel.

    fun togglePower() {
        focused?.togglePower()
        save()
    }

    fun selectTimbre(index: Int) {
        focused?.selectTimbre(index)
        save()
    }

    fun stepVolume(delta: Int) {
        focused?.stepVolume(delta)
        save()
    }

    /** Registers the loaded shapes and restores the last saved configuration onto them. */
    internal fun attach(loaded: List<SoundShape>, store: PlaygroundStore) {
        shapes = loaded
        this.store = store
        // The first time — or for shapes missing from the save — the defaults (the base layout).
        val saved = store.read().associateBy { it.node }
        shapes.forEach { shape ->
            // Hushed first if the instructions are up, so a restored "on" doesn't start sounding.
            shape.setHushed(showingInstructions)
            shape.apply(saved[shape.spec.node] ?: shape.original)
            // Start at the right size rather than easing into it from the default step.
            shape.levelScale = scaleForLevel(shape.level)
        }
    }

    internal fun detach() {
        save()
        focused = null
        isGrabbing = false
        shapes = emptyList()
        store = null
    }

    /** Back to the base layout — see the class comment. */
    fun reset() {
        shapes.forEach { it.apply(it.original) }
        save()
    }

    /** Writes the current configuration. Called after every user change. */
    fun save() {
        if (shapes.isEmpty()) return
        store?.write(shapes.map { it.state })
    }
}
