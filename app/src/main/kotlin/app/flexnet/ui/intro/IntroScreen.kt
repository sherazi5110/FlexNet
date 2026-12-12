package app.flexnet.ui.intro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The FlexNet red. */
val LogoRed = Color(0xFFE50914)

/**
 * The "F" of the FlexNet wordmark, traced from the Graphique font (res/font/graphique.ttf):
 * the letter's outline plus its block shadow. Units: 253 × 832, y down.
 */
private const val F_PATH =
    "M0 0H186L253 73V157H166V340H186L253 413V497H166V832H73L0 765ZM15 750H84V415H171V355H84V75H171V15H15Z"
private const val F_W = 253f
private const val F_H = 832f

/** Timeline, in milliseconds. */
private object T {
    const val STEM_IN = 150f
    const val STEM_DONE = 560f
    const val TOP_IN = 430f
    const val TOP_DONE = 740f
    const val MID_IN = 600f
    const val MID_DONE = 880f
    const val ZOOM_IN = 1850f
    const val ZOOM_DONE = 2600f
    const val STREAKS_IN = 2250f
    const val SPREAD_DONE = 2950f
    const val COLLAPSE_DONE = 3550f
    const val BEAM_DONE = 3950f
    const val END = 4250f
}

private class Streak(
    /** Final position, as a fraction of the width. */
    val target: Float,
    /** Width, as a fraction of the screen width. */
    val width: Float,
    val color: Color,
    val brightness: Float,
    val flicker: Float,
    val phase: Float,
)

/** Light streaks: warm reds and golds on the left, hot pinks and white in the middle, blues on the right. */
private fun makeStreaks(): List<Streak> {
    val rnd = Random(2024)
    val warm = listOf(Color(0xFFE50914), Color(0xFFFF2D2D), Color(0xFFB00710), Color(0xFFFF6D00), Color(0xFFFFB74D))
    val hot = listOf(Color(0xFFFF4081), Color(0xFFF06292), Color(0xFFE50914), Color(0xFFFFE0E0), Color(0xFFFF8A80))
    val cool = listOf(Color(0xFF2979FF), Color(0xFF00B0FF), Color(0xFF1A237E), Color(0xFF64B5F6), Color(0xFF00E5FF))
    return List(75) {
        val x = rnd.nextFloat() * 1.1f - 0.05f
        val palette = when {
            x < 0.42f -> if (rnd.nextFloat() < 0.85f) warm else hot
            x < 0.62f -> if (rnd.nextFloat() < 0.7f) hot else warm
            else -> if (rnd.nextFloat() < 0.8f) cool else hot
        }
        Streak(
            target = x,
            width = 0.002f + rnd.nextFloat() * rnd.nextFloat() * 0.022f,
            color = palette[rnd.nextInt(palette.size)],
            brightness = 0.45f + rnd.nextFloat() * 0.5f,
            flicker = 4f + rnd.nextFloat() * 10f,
            phase = rnd.nextFloat() * 2f * PI.toFloat(),
        )
    }
}

private val EaseIn = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)
private val EaseOut = CubicBezierEasing(0f, 0.55f, 0.45f, 1f)

private fun progress(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

/**
 * FlexNet's startup animation: the "F" builds up stroke by stroke, the camera dives into it,
 * it bursts into streaks of coloured light that collapse into one red beam, then fades to
 * black. A tap or any key skips it.
 */
@Composable
fun IntroScreen(onFinished: () -> Unit) {
    val finish by rememberUpdatedState(onFinished)
    val time = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    val path = remember { PathParser().parsePathString(F_PATH).toPath() }
    val streaks = remember { makeStreaks() }
    val done = remember { booleanArrayOf(false) }
    fun end() { if (!done[0]) { done[0] = true; finish() } }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        time.animateTo(T.END, tween(T.END.toInt(), easing = LinearEasing))
        end()
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(focus)
            .onKeyEvent { if (it.type == KeyEventType.KeyUp) end(); true }
            .focusable()
            .clickable(remember { MutableInteractionSource() }, indication = null) { end() },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value
            drawLetter(path, t)
            drawStreaks(streaks, t)
        }
    }
}

private fun DrawScope.drawLetter(path: Path, t: Float) {
    if (t > T.ZOOM_DONE) return
    // The letter is 40% of the screen height, centred.
    val letterH = size.height * 0.46f
    val s = letterH / F_H
    val w = F_W * s
    val left = (size.width - w) / 2
    val top = (size.height - letterH) / 2

    // Hold: a slow push-in. Zoom: dive into the stem.
    val hold = progress(t, T.MID_DONE, T.ZOOM_IN)
    val zoom = EaseIn.transform(progress(t, T.ZOOM_IN, T.ZOOM_DONE))
    val scale = 1f + 0.05f * hold + 18f * zoom
    val alpha = 1f - progress(t, T.STREAKS_IN - 50f, T.STREAKS_IN + 200f)
    // Zoom towards the stem's centre.
    val pivot = Offset(left + w * 0.33f, top + letterH * 0.55f)

    withTransform({ scale(scale, scale, pivot) }) {
        translate(left, top) {
            withTransform({ scale(s, s, Offset.Zero) }) {
                val stem = EaseOut.transform(progress(t, T.STEM_IN, T.STEM_DONE))
                val topArm = EaseOut.transform(progress(t, T.TOP_IN, T.TOP_DONE))
                val midArm = EaseOut.transform(progress(t, T.MID_IN, T.MID_DONE))
                val red = LogoRed.copy(alpha = alpha)

                // Soft glow once the letter is complete.
                val glow = progress(t, T.MID_IN, T.ZOOM_IN) * (1f - progress(t, T.ZOOM_IN, T.ZOOM_IN + 250f))
                if (glow > 0f) {
                    for (i in 1..4) {
                        drawPath(path, LogoRed.copy(alpha = 0.06f * glow), style = Stroke(width = i * 22f))
                    }
                }
                if (t >= T.MID_DONE) {
                    // Built: one shape, so fading it doesn't show the seams of the reveal.
                    drawPath(path, red)
                    return@withTransform
                }
                // Stem: grows upwards from the bottom.
                clipRect(0f, F_H * (1f - stem), F_W * 0.66f, F_H) { drawPath(path, red) }
                // Top arm and middle arm: wipe in from the left.
                clipRect(F_W * 0.33f, 0f, F_W * (0.33f + 0.67f * topArm), F_H * 0.3f) { drawPath(path, red) }
                clipRect(F_W * 0.33f, F_H * 0.38f, F_W * (0.33f + 0.67f * midArm), F_H * 0.62f) { drawPath(path, red) }
            }
        }
    }
}

private fun DrawScope.drawStreaks(streaks: List<Streak>, t: Float) {
    if (t < T.STREAKS_IN || t > T.BEAM_DONE) return
    val centre = 0.5f
    val spread = EaseOut.transform(progress(t, T.STREAKS_IN, T.SPREAD_DONE))
    val collapse = EaseIn.transform(progress(t, T.SPREAD_DONE, T.COLLAPSE_DONE))
    val fadeIn = progress(t, T.STREAKS_IN, T.STREAKS_IN + 350f)
    val fadeOut = 1f - progress(t, T.SPREAD_DONE + 250f, T.COLLAPSE_DONE)
    val seconds = t / 1000f

    for (st in streaks) {
        val open = centre + (st.target - centre) * spread
        val x = open + (centre - open) * collapse
        val wPx = max(1.5f, st.width * size.width * (1f - 0.6f * collapse))
        val flicker = 0.8f + 0.2f * sin(seconds * st.flicker + st.phase)
        val a = (st.brightness * flicker * fadeIn * fadeOut).coerceIn(0f, 1f)
        if (a <= 0.01f) continue
        streak(x * size.width, wPx, st.color.copy(alpha = a))
    }

    // The beam: a red bar that the streaks collapse into, narrows and fades out.
    val beamIn = progress(t, T.SPREAD_DONE + 150f, T.COLLAPSE_DONE)
    val beamOut = 1f - progress(t, T.COLLAPSE_DONE + 100f, T.BEAM_DONE)
    val beamA = min(beamIn, beamOut)
    if (beamA > 0f) {
        val narrow = progress(t, T.COLLAPSE_DONE, T.BEAM_DONE)
        val bw = size.width * (0.05f - 0.04f * FastOutSlowInEasing.transform(narrow))
        streak(size.width * centre, bw, LogoRed.copy(alpha = beamA))
        streak(size.width * centre, bw * 0.25f, Color(0xFFFF8A80).copy(alpha = beamA * 0.7f))
    }
}

/** A vertical streak of light: bright core, soft edges, screened onto what is below. */
private fun DrawScope.streak(cx: Float, w: Float, color: Color) {
    val half = w * 1.5f
    drawRect(
        brush = Brush.horizontalGradient(
            0f to Color.Transparent, 0.35f to color, 0.5f to color, 0.65f to color, 1f to Color.Transparent,
            startX = cx - half, endX = cx + half,
        ),
        topLeft = Offset(cx - half, 0f),
        size = Size(half * 2, size.height),
        blendMode = BlendMode.Screen,
    )
}
