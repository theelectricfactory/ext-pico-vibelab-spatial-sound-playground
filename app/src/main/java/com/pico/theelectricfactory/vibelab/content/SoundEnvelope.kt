package com.pico.theelectricfactory.vibelab.content

import android.content.res.AssetManager

/** Spacing of the envelope's values (ms). */
private const val ENVELOPE_STEP_MS = 20

/**
 * The animation curve of one sound — what a shape breathes with: a bump on each hit for the beats,
 * the slow swell for the tones.
 *
 * Computed ahead of time from the audio (one byte per
 * [ENVELOPE_STEP_MS] over the 12 s loop, 0 = quietest, 255 = loudest, already smoothed so only the
 * beat or the breath is left) and stored under `assets/envelopes/`. Loading is just reading those
 * bytes: no audio is decoded at startup.
 *
 * It is read by the shared beat clock ([beatClockMs]) rather than the player's position: every
 * sound runs on that clock, and asking a player where it is blocks the main thread.
 */
class SoundEnvelope private constructor(private val values: FloatArray) {

    /** The curve at [positionMs] into the loop, wrapping around; 0..1, interpolated between steps. */
    fun at(positionMs: Long): Float {
        val exact = positionMs.toFloat() / ENVELOPE_STEP_MS
        val i = Math.floorMod(exact.toLong(), values.size.toLong()).toInt()
        val next = (i + 1) % values.size
        val f = exact - kotlin.math.floor(exact)
        return values[i] + (values[next] - values[i]) * f
    }

    companion object {
        /** The curve for [audioPath] (`audio/<note>_<timbre>.wav`): `envelopes/<note>_<timbre>.env`. */
        fun forSound(assets: AssetManager, audioPath: String): SoundEnvelope {
            val name = audioPath.substringAfterLast('/').removeSuffix(".wav")
            val bytes = assets.open("envelopes/$name.env").use { it.readBytes() }
            require(bytes.isNotEmpty()) { "Empty envelope for $audioPath" }
            return SoundEnvelope(FloatArray(bytes.size) { (bytes[it].toInt() and 0xFF) / 255f })
        }
    }
}
