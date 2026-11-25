package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * The luminous ribbons and floating sparkles behind the [InstructionsPanel]: a few thin sine strands
 * that twist around each other, warm on the left and cool on the right, fading out at both ends.
 * Purely decorative — it doesn't follow the sound.
 *
 * Kept cheap on purpose, since the frame budget is tight:
 * - it draws at half resolution: the panel is [WAVES_WIDTH] × [WAVES_HEIGHT] dp and [FullSpaceStage]
 *   scales its entity up by [WAVES_ENTITY_SCALE] — soft lines don't need the pixels;
 * - it redraws at about [WAVES_FPS] fps, and only while [animate] is true (the instructions are up);
 * - only the draw phase reads the clock, so nothing recomposes; paths, brush and strokes are reused,
 *   and the glow is a few wider, fainter strokes stacked under each line rather than a blur.
 */
@Composable
fun InstructionsWaves(animate: Boolean) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            delay(1000L / WAVES_FPS)
            val now = withFrameNanos { it }
            time += (now - last) / 1e9f
            last = now
        }
    }

    val paths = remember { List(STRANDS.size) { Path() } }
    val sparkles = remember {
        val random = Random(7)
        List(SPARKLE_COUNT) {
            Sparkle(
                x = random.nextFloat(),
                y = random.nextFloat(),
                // Mostly tiny specks, with a few bigger ones.
                radius = 0.6f + random.nextFloat().let { it * it } * 3f,
                speed = 0.008f + random.nextFloat() * 0.02f,
                phase = random.nextFloat() * 2f * PI.toFloat(),
                color = SPARKLE_COLORS[random.nextInt(SPARKLE_COLORS.size)],
            )
        }
    }

    Spacer(
        Modifier.size(WAVES_WIDTH, WAVES_HEIGHT).drawWithCache {
            // Built once per size; only the draw below runs each frame.
            val w = size.width
            val h = size.height
            val brush = Brush.horizontalGradient(*RIBBON_STOPS, startX = 0f, endX = w)
            val glows = GLOW_LAYERS.map { (width, alpha) -> Stroke(width.toPx(), cap = StrokeCap.Round) to alpha }
            val line = Stroke(LINE_STROKE_DP.toPx(), cap = StrokeCap.Round)
            // Every bit of motion comes from the Strand's own parameters: all of them at 0 is a still,
            // straight line. 1 of amplitude or drift is this much of the height.
            val spread = h * 0.135f
            val step = w / POINTS_PER_STRAND
            onDrawBehind {
                val t = time
                paths.forEachIndexed { i, path ->
                    path.reset()
                    val strand = STRANDS[i]
                    // The whole strand slowly grows and settles (0 = it doesn't).
                    val breath =
                        if (strand.breath == 0f) 1f
                        else 0.55f + 0.45f * sin(strand.breath * t + strand.phase)
                    // The whole strand drifts up and down (0 = it doesn't).
                    val drift = strand.drift * spread * sin(0.4f * t + 2.1f * strand.phase)
                    for (p in 0..POINTS_PER_STRAND) {
                        val u = p.toFloat() / POINTS_PER_STRAND
                        // Its wave, plus a finer ripple running the opposite way, so neighbours keep
                        // crossing.
                        val own =
                            0.75f * sin(2f * PI.toFloat() * strand.cycles * u + strand.speed * t + strand.phase) +
                                0.25f * sin(2f * PI.toFloat() * 1.7f * strand.cycles * u - 1.3f * strand.speed * t)
                        // Its loops swell and shrink along the way, and the swells drift (0 = they
                        // don't).
                        val swell =
                            if (strand.swell == 0f) 1f
                            else 0.5f + 0.5f * sin(2f * PI.toFloat() * strand.swell * u - 0.3f * t + 1.7f * strand.phase)
                        val y = h / 2 + drift + spread * strand.amplitude * breath * swell * own
                        val x = p * step
                        if (p == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    // Widest and faintest first, so the halo fades out softly around the line.
                    glows.forEach { (glow, alpha) ->
                        drawPath(path, brush, alpha = alpha * strand.brightness, style = glow)
                    }
                    drawPath(path, brush, alpha = 0.9f * strand.brightness, style = line)
                }

                sparkles.forEach { s ->
                    // Rise slowly, wrapping around, and twinkle.
                    val y = ((s.y - s.speed * t) % 1f + 1f) % 1f
                    val twinkle = 0.5f + 0.5f * sin(1.3f * t + s.phase)
                    // Fade toward the edges, like the ribbons.
                    val edge = minOf(s.x, 1f - s.x, y, 1f - y).coerceIn(0f, 0.15f) / 0.15f
                    val alpha = twinkle * edge
                    val center = Offset(s.x * w, y * h)
                    val r = s.radius.dp.toPx()
                    drawCircle(s.color, radius = r * 3f, center = center, alpha = 0.12f * alpha)
                    drawCircle(s.color, radius = r, center = center, alpha = 0.85f * alpha)
                }
            }
        }
    )
}

/**
 * One ribbon strand: [cycles] across the panel's width (more is loopier; 0 makes the whole line
 * bob instead), [amplitude] of its wave, [speed] in radians per second (negative runs the other
 * way) and its starting [phase].
 *
 * [swell] is how many times its loops grow and shrink across the width, [breath] how fast the whole
 * strand grows and settles (radians per second), [drift] how far the whole strand floats up and
 * down, and [brightness] scales its opacity, so some read as near and some as faint. 0 turns
 * swell, breath and drift off. Keep amplitude + drift ≤ 3.5 or the line leaves the panel.
 */
private class Strand(
    val cycles: Float,
    val amplitude: Float,
    val speed: Float,
    val phase: Float,
    val swell: Float,
    val breath: Float,
    val brightness: Float,
    val drift: Float = 0f,
)

/** Mixed on purpose: a couple of wide, lazy swells, a few medium ones and some tight, busy loops. */
private val STRANDS =
    listOf(
        Strand(cycles = 2f, amplitude = 0.7f, speed = 0.30f, phase = 1.5f, swell = 0f, breath = 0f, brightness = 0.6f),
        Strand(cycles = 3f, amplitude = 0.5f, speed = 1.30f, phase = -0.5f, swell = 0f, breath = 0f, brightness = 0.5f),
        Strand(cycles = 4f, amplitude = 0.7f, speed = 1.9f, phase = -1f, swell = 0f, breath = 0f, brightness = 0.9f),
        Strand(cycles = 5f, amplitude = 1f, speed = 2.30f, phase = 1f, swell = 0f, breath = 0f, brightness = 0.7f),    )

private class Sparkle(
    val x: Float,
    val y: Float,
    val radius: Float,
    val speed: Float,
    val phase: Float,
    val color: Color,
)

/** Size of the waves panel in dp — half of what it shows; see [WAVES_ENTITY_SCALE]. */
private val WAVES_WIDTH = 1150.dp
private val WAVES_HEIGHT = 300.dp

/** [FullSpaceStage] scales the waves entity by this, so it draws at half resolution. */
internal const val WAVES_ENTITY_SCALE = 2f

/** How far behind the instructions panel the waves sit (m), for a bit of parallax. */
internal const val WAVES_DEPTH = 0.08f

private const val WAVES_FPS = 30

private const val POINTS_PER_STRAND = 96
private const val SPARKLE_COUNT = 80

private val LINE_STROKE_DP = 0.9.dp
/** The halo under each line: width and opacity of each layer, widest first. */
private val GLOW_LAYERS = listOf(16.dp to 0.03f, 9.dp to 0.06f, 4.dp to 0.12f)

/** Warm on the left, cool on the right, transparent at both ends. */
private val RIBBON_STOPS =
    arrayOf(
        0.00f to Color(0x00F5E37A),
        0.10f to Color(0xFFB6F09C),
        0.24f to Color(0xFFF5E37A),
        0.38f to Color(0xFFFFD6C2),
        0.62f to Color(0xFFC9A7FF),
        0.76f to Color(0xFFFF8ED8),
        0.90f to Color(0xFF8EC5FF),
        1.00f to Color(0x008EC5FF),
    )

private val SPARKLE_COLORS =
    listOf(Color(0xFFFF9ED8), Color(0xFFC9A7FF), Color(0xFFFFFFFF), Color(0xFF8EC5FF))
