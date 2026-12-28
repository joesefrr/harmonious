package app.harmonious.tv.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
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
}

private class Tinted(override val art: ImageBitmap, override val blurred: ImageBitmap, override val brightness: Float) :
    ScreenArt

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
    val tiny = Bitmap.createScaledBitmap(cover, 8, 8, true)
    val wide = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(wide)
    canvas.drawBitmap(tiny, null, Rect(0, -14, 64, 50), Paint(Paint.FILTER_BITMAP_FLAG))

    val pixels = IntArray(cover.width * cover.height)
    cover.getPixels(pixels, 0, cover.width, 0, 0, cover.width, cover.height)
    val color = artColor(pixels)
    canvas.drawColor(Color.argb(165, Color.red(color), Color.green(color), Color.blue(color)))

    val art = Bitmap.createScaledBitmap(wide, 640, 360, true)
    val shown = IntArray(wide.width * wide.height)
    wide.getPixels(shown, 0, wide.width, 0, 0, wide.width, wide.height)
    return Tinted(art.asImageBitmap(), wide.asImageBitmap(), artBrightness(shown))
}
