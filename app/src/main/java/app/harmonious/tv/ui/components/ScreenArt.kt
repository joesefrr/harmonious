package app.harmonious.tv.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import app.harmonious.tv.glass.artBrightness
import app.harmonious.tv.glass.artColor
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A screen's background and what glass panels need to know about it. */
interface ScreenArt {
    val art: ImageBitmap
    val blurred: ImageBitmap
    val brightness: Float

    /** The colour it is tinted with. */
    val color: Int
}

private class Tinted(
    override val art: ImageBitmap,
    override val blurred: ImageBitmap,
    override val brightness: Float,
    override val color: Int,
) : ScreenArt

/**
 * A soft background tinted from the picture at [url]. [fallback] until the first one has loaded,
 * and where there is no picture.
 */
@Composable
fun rememberArtBackground(url: String?, fallback: ScreenArt): ScreenArt {
    val context = LocalContext.current
    val background by produceState(fallback, url) {
        if (url == null) {
            value = fallback
            return@produceState
        }
        val request = ImageRequest.Builder(context).data(url).size(64).allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request)
        value = if (result is SuccessResult) {
            withContext(Dispatchers.Default) { tinted(result.image.toBitmap()) }
        } else {
            fallback
        }
    }
    return background
}

private fun tinted(cover: Bitmap): ScreenArt {
    // Shrinking the cover to a few pixels and stretching it back up blurs it cheaply.
    val tiny = Bitmap.createScaledBitmap(cover, 16, 16, true)
    val wide = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(wide)
    canvas.drawBitmap(tiny, null, Rect(0, -14, 64, 50), Paint(Paint.FILTER_BITMAP_FLAG))

    val soft = IntArray(wide.width * wide.height)
    wide.getPixels(soft, 0, wide.width, 0, 0, wide.width, wide.height)
    repeat(2) { boxBlur(soft, wide.width, wide.height, BLUR_RADIUS) }
    wide.setPixels(soft, 0, wide.width, 0, 0, wide.width, wide.height)

    val pixels = IntArray(cover.width * cover.height)
    cover.getPixels(pixels, 0, cover.width, 0, 0, cover.width, cover.height)
    val color = artColor(pixels)
    canvas.drawColor(Color.argb(165, Color.red(color), Color.green(color), Color.blue(color)))

    val art = Bitmap.createScaledBitmap(wide, 640, 360, true)
    val shown = IntArray(wide.width * wide.height)
    wide.getPixels(shown, 0, wide.width, 0, 0, wide.width, wide.height)
    return Tinted(art.asImageBitmap(), wide.asImageBitmap(), artBrightness(shown), color)
}

/** Averages every pixel with its neighbours within [radius], across and then down. */
private fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int) {
    fun pass(lines: Int, length: Int, index: (line: Int, at: Int) -> Int) {
        val source = IntArray(length)
        repeat(lines) { line ->
            for (at in 0 until length) source[at] = pixels[index(line, at)]
            for (at in 0 until length) {
                var red = 0
                var green = 0
                var blue = 0
                for (near in at - radius..at + radius) {
                    val c = source[near.coerceIn(0, length - 1)]
                    red += Color.red(c)
                    green += Color.green(c)
                    blue += Color.blue(c)
                }
                val count = radius * 2 + 1
                pixels[index(line, at)] = Color.rgb(red / count, green / count, blue / count)
            }
        }
    }
    pass(height, width) { line, at -> line * width + at }
    pass(width, height) { line, at -> at * width + line }
}

private const val BLUR_RADIUS = 4

/** The background before there is any art: a dark gradient that carries on from the splash screen. */
fun plainBackground(): ScreenArt {
    val art = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
    val top = Color.rgb(0x1B, 0x10, 0x35)
    val bottom = Color.rgb(0x0A, 0x08, 0x14)
    Canvas(art).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 36f, top, bottom, Shader.TileMode.CLAMP) })
    val pixels = IntArray(art.width * art.height)
    art.getPixels(pixels, 0, art.width, 0, 0, art.width, art.height)
    return Tinted(art.asImageBitmap(), art.asImageBitmap(), artBrightness(pixels), top)
}
