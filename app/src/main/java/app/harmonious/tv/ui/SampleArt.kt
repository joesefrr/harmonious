package app.harmonious.tv.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.harmonious.tv.glass.artBrightness
import app.harmonious.tv.ui.components.ScreenArt
import kotlin.random.Random

/** Generated stand-in for album art, until the app reads real covers from Jellyfin. */
class SampleAlbum(val title: String, val artist: String, seed: Int, colors: IntArray) : ScreenArt {
    override val art: ImageBitmap
    override val blurred: ImageBitmap
    override val brightness: Float
    override val color: Int = colors[1]

    init {
        val bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val random = Random(seed)
        canvas.drawColor(colors[0])
        // Hard-edged shapes make blur and refraction easy to judge.
        repeat(18) {
            paint.color = colors[1 + it % (colors.size - 1)]
            paint.alpha = 210
            paint.style = if (it % 3 == 0) Paint.Style.STROKE else Paint.Style.FILL
            paint.strokeWidth = 14f
            canvas.drawCircle(
                random.nextInt(640).toFloat(),
                random.nextInt(360).toFloat(),
                random.nextInt(24, 110).toFloat(),
                paint,
            )
        }
        art = bitmap.asImageBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        brightness = artBrightness(pixels)
        // Downscaling in two steps and drawing it back up gives a cheap, one-off blur.
        val half = Bitmap.createScaledBitmap(bitmap, 80, 45, true)
        blurred = Bitmap.createScaledBitmap(half, 20, 12, true).asImageBitmap()
    }
}

private fun colors(vararg values: Long) = IntArray(values.size) { values[it].toInt() }

fun sampleAlbums(): List<SampleAlbum> = listOf(
    SampleAlbum("Low Tide", "Sample Artist A", 1, colors(0xFF0B1D3A, 0xFF1FA2FF, 0xFF12D8FA, 0xFFA6FFCB)),
    SampleAlbum("Paper Suns", "Sample Artist B", 2, colors(0xFF3A0B1D, 0xFFFF512F, 0xFFF09819, 0xFFFFE29F)),
    SampleAlbum("Night Garden", "Sample Artist C", 3, colors(0xFF0D2818, 0xFF11998E, 0xFF38EF7D, 0xFFD4FC79)),
    SampleAlbum("Violet Hour", "Sample Artist D", 4, colors(0xFF1B1035, 0xFF8E2DE2, 0xFFDA22FF, 0xFFFFC3E1)),
    SampleAlbum("White Noise", "Sample Artist E", 5, colors(0xFFE8E8E8, 0xFFFFFFFF, 0xFFBDBDBD, 0xFF6E6E6E)),
)
