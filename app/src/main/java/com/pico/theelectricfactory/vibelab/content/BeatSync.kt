package com.pico.theelectricfactory.vibelab.content

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Length of every [Timbre.beatSynced] loop: 24 beats at 120 BPM (6 bars of 4/4). */
internal const val BEAT_LOOP_MS = 12_000L

/**
 * When the shared beat clock's loop starts ([SystemClock.elapsedRealtime] ms, modulo the loop).
 * [runBeatSync] moves it to follow the pulses: when the system stalls, every player slips by about
 * the same amount, so the clock slips with them rather than tugging each one back on its own.
 */
private var beatEpochMs = 0L

/** Where every [Timbre.beatSynced] loop is right now — one clock shared by all shapes. */
internal fun beatClockMs(): Long =
    Math.floorMod(SystemClock.elapsedRealtime() - beatEpochMs, BEAT_LOOP_MS)

/** How often the sync loop looks for players due a check (ms). */
private const val BEAT_SYNC_TICK_MS = 250L

/**
 * Check cadence right after a beat-synced sound starts, while it fades in (ms). A seek takes
 * ~0.25–0.5 s to show in the player's position, so checking sooner reads where it was.
 */
internal const val BEAT_SYNC_START_CHECK_MS = 500L

/** Check cadence once it plays steadily (ms). */
internal const val BEAT_SYNC_STEADY_CHECK_MS = 2_000L

/** Drift a beat-synced loop may keep after starting (ms); beyond it, it seeks again. */
internal const val BEAT_SYNC_TOLERANCE_MS = 10L

/** Drift a steadily playing loop may slip by before it is corrected (ms). */
internal const val BEAT_SYNC_SLIP_MS = 15L

/**
 * Drifts past this are corrected only once two readings in a row agree (ms): now and then a
 * position reads half a second off for a moment.
 */
internal const val BEAT_SYNC_SUSPECT_MS = 300L

/**
 * Readings this early in the loop (ms) are skipped: for about half a second after the loop
 * restarts, the position reads 0.4–0.6 s off.
 */
internal const val BEAT_SYNC_WRAP_GUARD_MS = 700L

/** Quick re-seeks at most per start, one per [BEAT_SYNC_START_CHECK_MS] — about 2 s. */
internal const val BEAT_SYNC_MAX_CORRECTIONS = 4

/**
 * Keeps the playing beat-synced sounds in time with each other, for as long as the calling
 * coroutine lives. Launched by [FullSpaceStage] on the main thread.
 *
 * The reference is the pulse that has played settled the longest. Each round, the clock is moved
 * onto it ([beatEpochMs]) and every other due pulse is measured against it. So what is kept is the
 * pulses' timing between themselves: a stall that slips all of them alike moves no one.
 * The reference's own reading counts only when it is steady (within tolerance) or when two in a
 * row agree; until then the round corrects nobody, so one bad reading can't drag the others.
 * With no reference yet (nothing settled), pulses line up on the clock as it stands.
 *
 * Reading a player's position waits on the audio engine — sometimes for seconds — so it never
 * happens on the main thread: the main thread only picks who is due ([SoundShape.beatSyncProbe])
 * and applies the result ([SoundShape.onBeatDrift]); the reads run on [Dispatchers.IO]. If one
 * stalls, only this loop waits.
 */

internal suspend fun runBeatSync(shapes: List<SoundShape>) {
    var reference: SoundShape? = null
    // A reading of the reference that moved and waits for a second one to agree.
    var pendingReferenceDrift: Long? = null
    while (true) {
        delay(BEAT_SYNC_TICK_MS)
        val now = SystemClock.elapsedRealtime()
        val due = shapes.mapNotNull { shape -> shape.beatSyncProbe(now)?.let { shape to it } }
        if (due.isEmpty()) continue
        val ref =
            shapes
                .filter { it.beatPlayer != null && it.beatSettled }
                .minByOrNull { it.beatStartedAtMs }
        if (ref !== reference) {
            reference = ref
            pendingReferenceDrift = null
        }
        val toRead =
            if (ref != null && due.none { it.first === ref }) due + (ref to ref.beatPlayer!!)
            else due
        val measured =
            withContext(Dispatchers.IO) {
                toRead.map { (shape, player) ->
                    val position = player.getCurrentPosition()
                    // Just after the loop restarts, the position reads ~0.5 s off for a moment.
                    val drift =
                        if (position < BEAT_SYNC_WRAP_GUARD_MS) null
                        else wrapDrift(position - beatClockMs())
                    Triple(shape, player, drift)
                }
            }

        var shift = 0L
        if (ref != null) {
            val refDrift = measured.first { it.first === ref }.third ?: continue
            val pending = pendingReferenceDrift
            val steady =
                kotlin.math.abs(refDrift) <= BEAT_SYNC_TOLERANCE_MS ||
                    (pending != null && kotlin.math.abs(refDrift - pending) <= BEAT_SYNC_TOLERANCE_MS)
            if (!steady) {
                pendingReferenceDrift = refDrift
                continue
            }
            pendingReferenceDrift = null
            // The clock moves onto the reference: it now reads where the reference is.
            beatEpochMs -= refDrift
            shift = refDrift
        }
        for ((shape, player, drift) in measured) {
            if (shape === ref || drift == null) continue
            shape.onBeatDrift(player, wrapDrift(drift - shift))
        }
    }
}

/** [d] ms wrapped to ±half a loop: a player just past the loop's end is a little ahead, not 12 s. */
private fun wrapDrift(d: Long): Long {
    val half = BEAT_LOOP_MS / 2
    return Math.floorMod(d + half, BEAT_LOOP_MS) - half
}
