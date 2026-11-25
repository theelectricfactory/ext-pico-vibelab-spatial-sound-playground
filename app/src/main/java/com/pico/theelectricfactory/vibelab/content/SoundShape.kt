package com.pico.theelectricfactory.vibelab.content

import kotlin.math.pow
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.audio.AudioInterpolatorType
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

/** Name of the light node each shape carries in the Editor scene. */
private const val LIGHT_NODE = "PointLight"

/**
 * The timbres every SoundShape has, in the order the controller lists them. A shape breathes with
 * the one it plays: each has an animation curve under `assets/envelopes/` (see [SoundEnvelope]).
 *
 * [beatSynced] pulses share one tempo across all shapes (120 BPM, 12 s loops on a 16th-note grid),
 * so they start at the shared [beatClockMs] position instead of at 0 and stay in phase.
 */
enum class Timbre(
    val fileSuffix: String,
    val beatSynced: Boolean = false,
) {
    // Swells every 3 s (6 beats at 120 BPM), peaking on the loop's 0/3/6/9 s like every note, so it
    // runs on the pulses' clock too.
    Glass("glass", beatSynced = true),
    // Its rhythm is the beating of its detuned saws, faster on higher notes (~2.2 s on D3 down to
    // ~0.9 s on F4). Not on the 120 BPM grid, but it starts on the pulses' clock, so it always sits
    // the same way against them.
    Synth("synth", beatSynced = true),
    // Its shimmer (beating partial pairs) sits on the grid, loudest on the loop's start, so it runs
    // on the pulses' clock.
    Bowl("bowl", beatSynced = true),
    // Synthesized an octave below the shape's note: a steady core with
    // two upper harmonics breathing every bar and every 2 bars. On the pulses' clock, their peaks
    // land on bar lines.
    Drone("drone", beatSynced = true),
    // Its swell is regular — every 4 s (A3, C4: every 2 s), on the grid, each note on its own
    // beat — so it runs on the pulses' clock.
    Alien("alien", beatSynced = true),
    // The pulses: put on one tempo for all (see BeatSync.kt). Each keeps its own rhythm and its own
    // place on the grid.
    Wood("wood", beatSynced = true),
    Arp("arp", beatSynced = true),
    Kalimba("kalimba", beatSynced = true),
    Drops("drops", beatSynced = true),
    Bass("bass", beatSynced = true),
}

/** The first [TONE_COUNT] timbres are sustained tones, the rest beats: the controller groups them. */
internal const val TONE_COUNT = 5

/**
 * One SoundShape as authored. [node] is the node name in the Spatial Editor scene — renaming it
 * there breaks the lookup here. [note] names its loops under `assets/audio/`: one mono file per
 * [Timbre], `<note>_<timbre>.wav`, all on the same note.
 *
 * [sound] (1–10, the controller's numbers), [level] (1–[VOLUME_LEVELS]) and [on] are the shape's
 * defaults: what it starts with the first time the app opens, and what Reset layout returns to.
 * Its default position is wherever it sits in the Editor scene.
 */
data class SoundShapeSpec(
    val node: String,
    val note: String,
    val sound: Int = 1,
    val level: Int = DEFAULT_LEVEL,
    val on: Boolean = false,
) {
    val sounds: List<String> = Timbre.entries.map { "audio/${note}_${it.fileSuffix}.wav" }
}

/**
 * The five SoundShapes of the scene, one note each from the D minor pentatonic scale — D F G A C,
 * which is also F major pentatonic. No two notes are a semitone apart, so any combination sounds
 * consonant, and the user can build both tonalities:
 * - D minor: Shape1 + Shape3 + Shape5 (D, A, F)
 * - F major: Shape3 + Shape4 + Shape5 (A, C, F)
 */
val SOUND_SHAPES =
    listOf(
        SoundShapeSpec("Shape1", "d3", sound = 8, level = 5, on = true), // Kalimba
        SoundShapeSpec("Shape2", "g3", sound = 3, level = 2, on = false),
        SoundShapeSpec("Shape3", "a3", sound = 2, level = 4, on = false),
        SoundShapeSpec("Shape4", "c4", sound = 5, level = 4, on = false),
        SoundShapeSpec("Shape5", "f4", sound = 1, level = 2, on = true), // Glass
    )

// ---------------------------------------------------------------------------------------------
// Tuning
// ---------------------------------------------------------------------------------------------

/** Volume steps, as in the design's volume meter. Each step is +12.5% volume and a bigger shape. */
internal const val VOLUME_LEVELS = 8
internal const val DEFAULT_LEVEL = 5

/** Size at step 1 and at step [VOLUME_LEVELS], relative to the authored size; linear in between. */
internal const val MIN_LEVEL_SCALE = 0.6f
internal const val MAX_LEVEL_SCALE = 1.6f

/** How fast the size follows a volume change (per second; higher = snappier). */
internal const val LEVEL_SCALE_EASE = 10f

/** On/off fade — the sound only. */
internal const val LOOP_FADE_MS = 1000L

/** Crossfade from one timbre to the next when another sound is picked. */
internal const val TIMBRE_CROSSFADE_MS = 400L

/** On/off ramp of the breathing and the glow: quicker than the sound, but not instant. */
internal const val LOOP_ANIMATION_RAMP_S = 0.25f

/**
 * Breathing: ±amplitude around the shape's size. It follows the playing sound's animation curve (its
 * [SoundEnvelope]) — biggest on a beat or at the top of a swell. [BREATH_PERIOD_S] is only the
 * fallback sine, for a sound whose curve couldn't be read.
 */
internal const val BREATH_AMPLITUDE = 0.16f
internal const val BREATH_PERIOD_S = 2.4f

/** How quickly the breathing follows the loudness (s): lower = twitchier, higher = smoother. */
internal const val ENVELOPE_SMOOTHING_S = 0.06f

/**
 * Reads the animation curve this far ahead of the beat clock (ms), to make up for audio output
 * latency if the shape looks late against what you hear.
 */
internal const val ENVELOPE_LOOKAHEAD_MS = 0L

/**
 * Brightness of a shape's colour, on and off: the base colour is multiplied by this (1 = the full
 * sound colour, lower = darker). Switching ramps between the two over [LOOP_ANIMATION_RAMP_S].
 * Emissive light can only add brightness, so dimming has to go through the base colour.
 */
internal const val ACTIVE_BRIGHTNESS = 0.6f
internal const val DEACTIVATED_BRIGHTNESS = 0.35f

/**
 * Breathing in brightness: a playing shape goes from [ACTIVE_BRIGHTNESS] at its smallest to
 * [ACTIVE_BRIGHTNESS] + this at its biggest. 0 = no brightness pulse.
 */
internal const val BREATH_BRIGHTNESS = 0.1f

/**
 * Peak emissive glow of a playing shape, as a multiple of its colour. It pulses with the breathing:
 * 0 when the shape is at its smallest, this at its biggest. Off (0) for now — the breathing shows
 * through [BREATH_BRIGHTNESS] instead; raise it to layer a glow on top.
 *
 * Not linear: [Color4] values are gamma (sRGB), and the light they give goes roughly with the value
 * to the power 2.2 — 0.05 gives about a fifth of the light of 0.1, 0.07 about half.
 */
internal const val GLOW_ACTIVE = 0f

/**
 * One colour per sound, in [Timbre] order. It replaces the shape's authored base colour.
 *
 * The same hues as the design's spectral accent (#FFB547 → #B6F36B → #C9F7EA → #B9A6FF → #FF8FC7),
 * pushed toward fuller saturation so they read as colour, not near-white, on the 3D objects.
 * Written as Compose `Color` literals so Android Studio shows a swatch in the gutter — click it to
 * open the colour picker. Format `0xAARRGGBB`; keep alpha at FF.
 */
internal val TIMBRE_COLORS: List<Color4> =
    listOf(
            Color(0xFFFFA84D), // 1 · Glass — orange
            Color(0xFFB2FF6C), // 2 · Synth — lime
            Color(0xFF81F3D8), // 3 · Bowl — mint
            Color(0xFF7A6CFF), // 4 · Drone — indigo
            Color(0xFFF57CB8), // 5 · Alien — pink
            Color(0xFFE0A86A), // 6 · Wood — tan
            Color(0xFFFFE36C), // 7 · Arp — yellow
            Color(0xFFA088F6), // 8 · Kalimba — lavender
            Color(0xFF5CE6F2), // 9 · Drops — cyan
            Color(0xFFAD4DD0), // 10 · Bass — green
        )
        .map { it.toColor4() }

/**
 * One light colour per sound, in [Timbre] order, for the shape's `PointLight` (authored in the
 * Editor as a child of each shape) — and so for the glow it casts on the room ([RoomGlow]). A
 * palette of its own, apart from [TIMBRE_COLORS]: the light can complement the object's colour
 * rather than repeat it. Compose `Color` literals, so Android Studio shows a swatch to open the
 * picker. Format `0xAARRGGBB`; keep alpha at FF.
 */
internal val TIMBRE_LIGHT_COLORS: List<Color4> =
    listOf(
            Color(0xFFFFD08A), // 1 · Glass — warm amber
            Color(0xFF5CF2C8), // 2 · Synth — aqua
            Color(0xFF6FC8FF), // 3 · Bowl — sky
            Color(0xFFB06CFF), // 4 · Drone — violet
            Color(0xFFFF5CD0), // 5 · Alien — magenta
            Color(0xFFFF8A3D), // 6 · Wood — ember
            Color(0xFFFFC83D), // 7 · Arp — gold
            Color(0xFFFF7A9C), // 8 · Kalimba — rose
            Color(0xFF4D8CFF), // 9 · Drops — blue
            Color(0xFF3DE0A0), // 10 · Bass — jade
        )
        .map { it.toColor4() }

/**
 * Intensity of a shape's `PointLight`, off and on. Switching ramps between the two together with the
 * brightness, over [LOOP_ANIMATION_RAMP_S]. Off matches the 2500 authored in the Editor.
 */
internal const val LIGHT_INTENSITY_OFF = 2500f
internal const val LIGHT_INTENSITY_ON = 4000f

/**
 * How much the volume moves the light's intensity, on top of off/on: × (1 − this) at the lowest
 * step up to × (1 + this) at the highest. Small, so on/off stays the main difference.
 */
internal const val LIGHT_VOLUME_SWING = 0.15f

internal fun timbreLightColor(index: Int): Color4 = TIMBRE_LIGHT_COLORS[index % TIMBRE_LIGHT_COLORS.size]

/** How fast a shape's colour follows a change of sound (per second; higher = quicker). */
internal const val TIMBRE_COLOR_EASE = 6f

/** Compose sRGB colour → [Color4], which holds the same gamma (sRGB) values. */
private fun Color.toColor4() = Color4(red, green, blue, alpha)

internal fun timbreColor(index: Int): Color4 = TIMBRE_COLORS[index % TIMBRE_COLORS.size]

internal fun volumeForLevel(level: Int): Float = level.toFloat() / VOLUME_LEVELS

internal fun scaleForLevel(level: Int): Float =
    MIN_LEVEL_SCALE + (MAX_LEVEL_SCALE - MIN_LEVEL_SCALE) * (level - 1) / (VOLUME_LEVELS - 1)

/** Position, volume step, on/off and timbre of one SoundShape — what the playground saves. */
data class SoundShapeState(
    val node: String,
    val position: Vector3,
    val level: Int,
    val isOn: Boolean,
    val timbre: Int = 0,
)

/**
 * One sound of a SoundShape, loaded, with its loudness over time (null if it couldn't be read). Its
 * player is prepared only while it sounds — see [SoundShape].
 */
class Voice(
    val audio: AudioResource,
    val envelope: SoundEnvelope?,
)

/**
 * A SoundShape at runtime: its entity, its sounds, and the state the user changes.
 *
 * Power toggles its looping sound (1 s fade) and it breathes while it plays. The volume is one of
 * [VOLUME_LEVELS] steps and sets its size too; picking a [Timbre] crossfades to that sound. Volume
 * and sound only change while it is on.
 *
 * [isOn], [timbre] and [level] are Compose state, so the object's controller panel follows them.
 * Interaction writes here on the main thread; [SoundShapeSystem] reads it every frame to drive the
 * animation, the size, the glow and the volume.
 */
class SoundShape(
    val spec: SoundShapeSpec,
    val entity: Entity,
    /** One per entry of [SoundShapeSpec.sounds], in the same order. */
    private val voices: List<Voice>,
) {
    /** The layout authored in the Editor — what Reset returns to. */
    val original: SoundShapeState

    var isOn by mutableStateOf(false)
        private set

    /** Volume step, 1..[VOLUME_LEVELS]. */
    var level by mutableIntStateOf(DEFAULT_LEVEL)
        private set

    /** The size on screen, easing toward [scaleForLevel] of [level]. Breathing multiplies on top. */
    internal var levelScale = scaleForLevel(DEFAULT_LEVEL)

    /** Ramps 0 → 1 on and 1 → 0 off, over [LOOP_ANIMATION_RAMP_S]. Drives breathing and glow. */
    internal var activity = 0f

    /** Seconds into the fallback breathing cycle. */
    internal var breathTime = 0f

    /** The smoothed loudness the breathing follows, 0..1. */
    internal var envelope = 0.5f

    /**
     * Where the breath is right now (0 = smallest, 1 = biggest): the playing sound's animation curve
     * at the shared beat clock. Every sound runs on that clock, so this is where it is playing —
     * without asking the player, which blocks the main thread. Null when it has no curve.
     */
    internal fun envelopeNow(): Float? {
        val envelope = voices[timbre].envelope ?: return null
        return envelope.at(beatClockMs() + ENVELOPE_LOOKAHEAD_MS)
    }

    // Beat sync, driven by [runBeatSync]: it asks [beatSyncProbe] which player to measure, reads its
    // position off the main thread and hands the result to [onBeatDrift].

    /**
     * Quick re-seeks left for the beat-synced player that just started, when it is next due a
     * check ([SystemClock.elapsedRealtime] ms), and an unconfirmed drift waiting for a second
     * reading to agree with it (null when there is none).
     */
    private var syncChecksLeft = 0
    private var nextSyncCheckMs = 0L
    private var lastSlip: Long? = null

    /**
     * How far ahead of [beatClockMs] this shape seeks each sound so it lands on it (ms), by timbre
     * index: a player's seeks land late by a roughly steady amount, learned from where each one
     * landed. [seekedLast] is true while the next check is the first since a seek.
     */
    private val seekLeads = mutableMapOf<Int, Long>()
    private var seekedLast = false

    /** When the playing beat-synced player started ([SystemClock.elapsedRealtime] ms). */
    internal var beatStartedAtMs = 0L
        private set

    /** The beat-synced player sounding now, or null. Reads only this shape's own state. */
    internal val beatPlayer: AudioPlayerController?
        get() =
            if (isPlaying && Timbre.entries[timbre].beatSynced) {
                players[timbre]?.takeIf { it !in pendingPauses }
            } else {
                null
            }

    /** True once the beat-synced player has finished lining up after it started. */
    internal val beatSettled: Boolean
        get() = syncChecksLeft == 0

    /** Seeks [p] to where the beat clock is now, ahead by the lead learned for this sound. */
    private fun seekToBeat(p: AudioPlayerController) {
        p.seekTo(Math.floorMod(beatClockMs() + (seekLeads[timbre] ?: 0L), BEAT_LOOP_MS))
        seekedLast = true
    }

    /**
     * The beat-synced player due a position check at [nowMs], or null. Only reads this shape's own
     * state — never the player — so it is cheap on the main thread.
     */
    internal fun beatSyncProbe(nowMs: Long): AudioPlayerController? {
        val p = beatPlayer
        if (p == null) {
            syncChecksLeft = 0
            lastSlip = null
            return null
        }
        if (nowMs < nextSyncCheckMs) return null
        nextSyncCheckMs =
            nowMs + if (syncChecksLeft > 0) BEAT_SYNC_START_CHECK_MS else BEAT_SYNC_STEADY_CHECK_MS
        return p
    }

    /**
     * [player] was measured [drift] ms off the beat — the other pulses, see [runBeatSync]. Main
     * thread.
     *
     * A seek lands 80–250 ms late, by a different amount per player — audible on a 16th-note grid.
     * So right after the sound starts, while it is still fading in and a jump can't be heard, each
     * check seeks again with the lead corrected by what it measured.
     *
     * After that, a slip past [BEAT_SYNC_SLIP_MS] is corrected once two checks in a row agree on
     * it. So is any drift past [BEAT_SYNC_SUSPECT_MS], even while starting: a single reading that
     * far off is usually a bad one, but two that agree are real and get fixed however big.
     */
    internal fun onBeatDrift(player: AudioPlayerController, drift: Long) {
        // The sound changed or stopped while it was being measured.
        if (player !== beatPlayer) return
        val starting = syncChecksLeft > 0
        val tolerance = if (starting) BEAT_SYNC_TOLERANCE_MS else BEAT_SYNC_SLIP_MS
        if (kotlin.math.abs(drift) <= tolerance) {
            if (seekedLast) learnLead(drift)
            seekedLast = false
            syncChecksLeft = 0
            lastSlip = null
            return
        }
        val suspect = kotlin.math.abs(drift) > BEAT_SYNC_SUSPECT_MS
        if (!starting || suspect) {
            val previous = lastSlip
            lastSlip = drift
            if (previous == null || kotlin.math.abs(drift - previous) > BEAT_SYNC_TOLERANCE_MS) return
        }
        lastSlip = null
        // Right after a seek, a believable drift is how wrong the lead was; otherwise it slipped.
        if (seekedLast && !suspect) learnLead(drift)
        if (starting) syncChecksLeft--
        seekToBeat(player)
    }

    private fun learnLead(drift: Long) {
        seekLeads[timbre] = (seekLeads[timbre] ?: 0L) - drift
    }

    /** Index into [voices] of the timbre that plays. */
    var timbre by mutableIntStateOf(0)
        private set

    /**
     * The players prepared right now, by timbre index. Only sounding ones exist — the playing timbre,
     * plus the one fading out during a crossfade — because an app may hold at most 40 object-audio
     * players, and five shapes with one per timbre would pass that. A player is prepared when its
     * sound starts and closed once it has faded out.
     */
    private val players = mutableMapOf<Int, AudioPlayerController>()

    /** The player of the current timbre, prepared if needed; null if it can't be. */
    private val player: AudioPlayerController?
        get() =
            players[timbre]
                ?: entity
                    .prepareAudio(voices[timbre].audio)
                    .takeIf { it.valid }
                    ?.also {
                        it.setLoop(true)
                        players[timbre] = it
                    }

    /** Faded-out players and the seconds left until they are paused. */
    private val pendingPauses = mutableMapOf<AudioPlayerController, Float>()

    private val authoredScale: Vector3

    /** Visual centre relative to the pivot, and half the height, at the authored size, in parent space. */
    private val centerOffset: Vector3
    private val authoredHalfHeight: Float
    private val authoredRadius: Float
    private val baseColors: List<Pair<PhysicallyBasedMaterial, Color4>>
    private var lastGlow = Float.NaN
    private var lastPulse = Float.NaN
    private var lastColor: Color4? = null

    /** The colour on screen, easing toward [timbreColor] of [timbre] by [SoundShapeSystem]. */
    internal var color: Color4 = timbreColor(0)

    /**
     * The shape's own light — the `PointLight` child authored in the Editor — or null if it has none.
     * Its colour follows the sound; see [lightColor].
     */
    private val lightNode: Entity? = entity.findEntity(LIGHT_NODE)
    private val light: PointLightComponent? =
        lightNode?.components?.get(PointLightComponent::class.java)

    /** The shape's light as it is now, placed in the container's (Stage) space — for [RoomGlow]. */
    internal fun lightInContainer(): RoomLight? {
        val light = light ?: return null
        val node = lightNode ?: return null
        if (!node.enabled) return null
        return RoomLight(
            node.convertPositionTo(Vector3(0f, 0f, 0f), null),
            light.color,
            light.intensity,
            light.attenuationRadius,
        )
    }

    /** The light colour now, easing toward [timbreLightColor] of [timbre] by [SoundShapeSystem]. */
    internal var lightColor: Color4 = timbreLightColor(0)
    private var lastLightColor: Color4? = null
    private var lastLightIntensity = Float.NaN

    init {
        val transform = entity.components[TransformComponent::class.java]!!
        authoredScale = transform.scaleVector.copy()
        original =
            SoundShapeState(
                spec.node,
                transform.position.copy(),
                level = spec.level.coerceIn(1, VOLUME_LEVELS),
                isOn = spec.on,
                timbre = (spec.sound - 1).coerceIn(0, voices.size - 1),
            )
        baseColors = pbrMaterials(entity).map { it to it.getBaseColor() }
        val parent = entity.getParent()
        // Not enabledOnly: shapes are measured while the scene is still hidden.
        val bounds = entity.getVisualBounds(parent, recursive = true, enabledOnly = false)
        val pivot = transform.position
        centerOffset =
            Vector3(bounds.center.x - pivot.x, bounds.center.y - pivot.y, bounds.center.z - pivot.z)
        authoredHalfHeight = bounds.halfExtent.y
        authoredRadius = maxOf(bounds.halfExtent.x, bounds.halfExtent.y, bounds.halfExtent.z)
    }

    val state: SoundShapeState
        get() = SoundShapeState(spec.node, transform().position.copy(), level, isOn, timbre)

    fun togglePower() = switchPower(!isOn)

    /** Picks a sound; crossfades to it. Only while on — the controller disables it when off. */
    fun selectTimbre(index: Int) {
        if (isOn) switchTimbre(index.coerceIn(0, voices.size - 1))
    }

    /** One volume step up or down. Only while on — the controller disables it when off. */
    fun stepVolume(delta: Int) {
        if (isOn) level = (level + delta).coerceIn(1, VOLUME_LEVELS)
    }

    fun apply(state: SoundShapeState) {
        transform().setPosition(state.position)
        level = state.level.coerceIn(1, VOLUME_LEVELS)
        switchTimbre(state.timbre.coerceIn(0, voices.size - 1))
        // A restored or reset layout shows its colours straight away rather than easing into them.
        color = timbreColor(timbre)
        lightColor = timbreLightColor(timbre)
        switchPower(state.isOn)
    }

    /**
     * True while the whole playground is paused (the instructions panel is up): the shape is silent
     * and still even if it is on. [isOn] is untouched — it is what the panel shows and what is
     * saved — so un-hushing brings back exactly the shapes that were on.
     */
    var hushed = false
        private set

    /** Actually sounding (and breathing) right now: on, and not [hushed]. */
    val isPlaying: Boolean
        get() = isOn && !hushed

    fun setHushed(value: Boolean) {
        if (value == hushed) return
        val wasPlaying = isPlaying
        hushed = value
        if (isPlaying && !wasPlaying) fadeIn(player, LOOP_FADE_MS)
        if (!isPlaying && wasPlaying) fadeOut(players[timbre], LOOP_FADE_MS)
    }

    private fun switchPower(on: Boolean) {
        if (on == isOn) return
        val wasPlaying = isPlaying
        isOn = on
        if (isPlaying && !wasPlaying) fadeIn(player, LOOP_FADE_MS)
        if (!isPlaying && wasPlaying) fadeOut(players[timbre], LOOP_FADE_MS)
    }

    private fun switchTimbre(index: Int) {
        if (index == timbre) return
        val from = players[timbre]
        timbre = index
        if (isPlaying) {
            fadeOut(from, TIMBRE_CROSSFADE_MS)
            fadeIn(player, TIMBRE_CROSSFADE_MS)
        }
    }

    private fun fadeIn(p: AudioPlayerController?, ms: Long) {
        p ?: return
        pendingPauses.remove(p)
        if (!p.isPlaying()) {
            p.setVolume(0f)
            p.play()
            // After play(): play() starts from 0, so a seek before it is lost.
            if (Timbre.entries[timbre].beatSynced) {
                seekToBeat(p)
                beatStartedAtMs = SystemClock.elapsedRealtime()
                syncChecksLeft = BEAT_SYNC_MAX_CORRECTIONS
                nextSyncCheckMs = beatStartedAtMs + BEAT_SYNC_START_CHECK_MS
                lastSlip = null
            }
        }
        p.fade(1f, ms, AudioInterpolatorType.LINEAR)
    }

    /** Fades out, then [SoundShapeSystem] pauses it via [updatePauses] — fades don't pause. */
    private fun fadeOut(p: AudioPlayerController?, ms: Long) {
        p ?: return
        p.fade(0f, ms, AudioInterpolatorType.LINEAR)
        pendingPauses[p] = ms / 1000f
    }

    /**
     * Called every frame by [SoundShapeSystem]: releases the players whose fade-out has finished
     * (fades don't pause), so silent sounds hold no player.
     */
    internal fun updatePauses(dt: Float) {
        if (pendingPauses.isEmpty()) return
        val done = mutableListOf<AudioPlayerController>()
        for ((p, left) in pendingPauses) {
            if (left - dt <= 0f) done += p else pendingPauses[p] = left - dt
        }
        done.forEach { p ->
            pendingPauses.remove(p)
            p.stop()
            p.close()
            players.entries.removeAll { it.value === p }
        }
    }

    /** Applies [levelScale] times the animation [factor] (breathing) to the authored size. */
    internal fun applyScale(factor: Float) {
        val s = levelScale * factor
        transform()
            .setScaleVector(Vector3(authoredScale.x * s, authoredScale.y * s, authoredScale.z * s))
    }

    /**
     * Paints the materials with the sound's [color]. [activity] sets the base colour's brightness:
     * 0 = off, at [DEACTIVATED_BRIGHTNESS]; 1 = on, at [ACTIVE_BRIGHTNESS]. [pulse] (0..1, follows
     * the breathing — 0 at the smallest, 1 at the biggest) adds up to [BREATH_BRIGHTNESS] to that
     * and drives the emission up to [GLOW_ACTIVE]. The authored alpha is kept. Skips the write
     * when nothing changed noticeably.
     */
    internal fun applyGlow(activity: Float, pulse: Float) {
        if (
            kotlin.math.abs(activity - lastGlow) < 0.005f &&
                kotlin.math.abs(pulse - lastPulse) < 0.005f &&
                color == lastColor
        ) {
            return
        }
        lastGlow = activity
        lastPulse = pulse
        lastColor = color
        val brightness =
            DEACTIVATED_BRIGHTNESS +
                (ACTIVE_BRIGHTNESS - DEACTIVATED_BRIGHTNESS) * activity +
                BREATH_BRIGHTNESS * pulse
        // Gamma-correct the pulse so the light rises and falls evenly, instead of sitting near dark
        // for most of the breath and flashing at the peak.
        val emission = GLOW_ACTIVE * pulse.pow(1f / 2.2f)
        for ((material, base) in baseColors) {
            material.setBaseColor(color.scaled(brightness, base.alpha))
            material.setEmissiveColor(color.scaled(emission, 1f))
        }
    }

    /**
     * Applies size, colour, brightness and light right now, instead of waiting for the next
     * [SoundShapeSystem] frame — so the shape is already right the moment the scene is shown.
     */
    internal fun showFinalLook() {
        applyScale(1f)
        applyGlow(activity, 0f)
        applyLight()
    }

    /**
     * Writes [lightColor] and the intensity to the shape's light, when it has one and they changed.
     * The intensity ramps off → on with [activity], times a small swing with the volume that follows
     * the eased size ([levelScale]), so it glides with the shape rather than jumping a step.
     */
    internal fun applyLight() {
        val light = light ?: return
        if (lightColor != lastLightColor) {
            lastLightColor = lightColor
            light.color = lightColor
        }
        val volume = ((levelScale - MIN_LEVEL_SCALE) / (MAX_LEVEL_SCALE - MIN_LEVEL_SCALE)).coerceIn(0f, 1f)
        val intensity =
            (LIGHT_INTENSITY_OFF + (LIGHT_INTENSITY_ON - LIGHT_INTENSITY_OFF) * activity) *
                (1 + LIGHT_VOLUME_SWING * (2 * volume - 1))
        // Written as "not within 1" so the first call, against NaN, writes too.
        if (!(kotlin.math.abs(intensity - lastLightIntensity) <= 1f)) {
            lastLightIntensity = intensity
            light.intensity = intensity
        }
    }

    fun release() {
        players.values.forEach {
            it.stop()
            it.close()
        }
        players.clear()
        pendingPauses.clear()
        voices.forEach { it.audio.close() }
    }

    /** Half the current height, following the size of its volume step. */
    internal fun currentHalfHeight(): Float = authoredHalfHeight * levelScale

    /** Radius of a sphere around the shape now (its largest half extent) — for [LineOfSight]. */
    internal fun currentRadius(): Float = authoredRadius * levelScale

    /** The visual centre now, in the container's (Stage) space — for placing the controller. */
    internal fun visualCenterInContainer(): Vector3? {
        val parent = entity.getParent() ?: return null
        val p = transform().position
        val local =
            Vector3(
                p.x + centerOffset.x * levelScale,
                p.y + centerOffset.y * levelScale,
                p.z + centerOffset.z * levelScale,
            )
        return parent.convertPositionTo(local, null)
    }

    private fun transform() = entity.components[TransformComponent::class.java]!!
}

/** Tags a SoundShape's entity so [SoundShapeSystem] and the gestures can find it. */
class SoundShapeComponent(val shape: SoundShape? = null) : Component() {
    override fun clone(): Component = SoundShapeComponent(shape)
}

/** The SoundShape this entity belongs to — the entity itself or its nearest tagged ancestor. */
internal fun Entity.soundShape(): SoundShape? {
    var e: Entity? = this
    while (e != null) {
        e.components[SoundShapeComponent::class.java]?.shape?.let {
            return it
        }
        e = e.getParent()
    }
    return null
}

private fun Color4.scaled(k: Float, alpha: Float) = Color4(red * k, green * k, blue * k, alpha)

/** A detached copy, so a stored value doesn't follow later edits of the transform. */
private fun Vector3.copy() = Vector3(x, y, z)

private fun pbrMaterials(entity: Entity): List<PhysicallyBasedMaterial> {
    val own =
        entity.components[ModelComponent::class.java]?.materials?.filterIsInstance<
            PhysicallyBasedMaterial
        >() ?: emptyList()
    return own + entity.getChildren().flatMap { pbrMaterials(it) }
}
