package app.harmonious.tv.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import app.harmonious.tv.data.Spectrum
import app.harmonious.tv.playback.AudioTap
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The levels the visualizer draws. The drawing functions read [frame], so that a new set of levels
 * only redraws and never recomposes the screen.
 */
class Levels {
    private val spectrum = Spectrum(BANDS)
    private val window = FloatArray(Spectrum.SIZE)
    private val heard = FloatArray(BANDS)
    private val shown = FloatArray(BANDS)
    private var bass = 0f
    private var seconds by mutableStateOf(0f)
    private var frame by mutableLongStateOf(0L)

    /**
     * Moves the levels on towards what is being heard, or towards silence when not [playing].
     * False once they have come to rest.
     */
    fun step(playing: Boolean, nanos: Long): Boolean {
        val rate = if (playing) AudioTap.read(window) else 0
        if (rate > 0) spectrum.analyze(window, rate, heard) else heard.fill(0f)
        var moving = false
        // Quick to rise with a beat and slow to fall back, so that it reads as movement and not flicker.
        for (i in shown.indices) {
            shown[i] += (heard[i] - shown[i]) * if (heard[i] > shown[i]) 0.7f else 0.22f
            if (shown[i] > 0.005f) moving = true else shown[i] = 0f
        }
        var low = 0f
        for (i in 0 until BASS_BANDS) low += heard[i]
        // Raised to a power so that the beat stands out from the steady part.
        bass += ((low / BASS_BANDS).pow(3) - bass) * 0.5f
        if (bass > 0.005f) moving = true else bass = 0f
        if (playing) seconds = (nanos / 1_000_000 % 1_000_000) / 1000f
        frame++
        return playing || moving
    }

    /** Spectrum bars standing on [base]. */
    fun DrawScope.bars(left: Float, width: Float, base: Float, tallest: Float, alpha: Float) {
        frame
        val each = width / BANDS
        val thick = each * 2 / 3
        val color = Color.White.copy(alpha = alpha)
        for (i in 0 until BANDS) {
            val height = shown[i] * tallest + 4.dp.toPx()
            drawRoundRect(
                color,
                Offset(left + i * each + (each - thick) / 2, base - shown[i] * tallest),
                Size(thick, height),
                CornerRadius(thick / 2),
            )
        }
    }

    /** Bars pointing out from a circle, the same on both sides of it. */
    fun DrawScope.ring(center: Offset, inner: Float, reach: Float, alpha: Float) {
        frame
        val thick = 3.dp.toPx()
        val color = Color.White.copy(alpha = alpha)
        val count = BANDS * 2
        for (i in 0 until count) {
            val length = shown[if (i < BANDS) i else count - 1 - i] * reach + thick
            rotate(i * 360f / count, center) {
                drawRoundRect(
                    color,
                    Offset(center.x - thick / 2, center.y - inner - length),
                    Size(thick, length),
                    CornerRadius(thick / 2),
                )
            }
        }
    }

    /** Coloured light, drifting slowly and swelling with the bass. */
    fun DrawScope.glow(colors: List<Color>, screen: Size) {
        frame
        SPOTS.forEachIndexed { i, (x, y) ->
            val center = Offset(
                screen.width * x + sin(seconds * 0.4f + i * 2) * 70.dp.toPx(),
                screen.height * y + cos(seconds * 0.3f + i) * 50.dp.toPx(),
            )
            val radius = 210.dp.toPx() + bass * 170.dp.toPx() + shown[i * BANDS / SPOTS.size] * 60.dp.toPx()
            val color = colors[i % colors.size]
            val brush = Brush.radialGradient(
                listOf(color.copy(alpha = 0.18f + bass * 0.4f), color.copy(alpha = 0f)),
                center,
                radius,
            )
            drawCircle(brush, radius, center)
        }
    }

    private companion object {
        const val BANDS = 48

        /** The bands below about 150 Hz. */
        const val BASS_BANDS = 11

        /** Where the lights sit, as parts of the screen's width and height. */
        val SPOTS = listOf(0.24f to 0.56f, 0.73f to 0.30f, 0.65f to 0.85f)
    }
}

/** Bright colours for [Levels.glow] in the hue of [art], which is darkened for text to sit on. */
fun glowColors(art: Int): List<Color> {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(art, hsv)
    // A grey cover has no hue to speak of; keep its light white rather than inventing one.
    val saturation = if (hsv[1] < 0.15f) hsv[1] else hsv[1].coerceAtLeast(0.65f)
    return listOf(0f, 28f, -45f).map { turn ->
        Color.hsv((hsv[0] + turn + 360f) % 360f, saturation, 1f)
    }
}

/** Listens to the player for as long as this is on screen, redrawing about 30 times a second. */
@Composable
fun rememberLevels(playing: Boolean): Levels {
    val levels = remember { Levels() }
    LaunchedEffect(levels, playing) {
        var last = 0L
        var moving = true
        while (moving) {
            withFrameNanos { now ->
                // Every other frame is enough, and leaves the rest for the remote.
                if (now - last >= FRAME_NANOS) {
                    last = now
                    moving = levels.step(playing, now)
                }
            }
        }
    }
    return levels
}

private const val FRAME_NANOS = 30_000_000L
