package app.harmonious.tv.glass

private const val LIGHTEST = 0.28f
private const val DARKEST = 0.60f

/**
 * How strong the black tint behind white text must be for art of this [brightness]
 * (0 black, 1 white). Dark art keeps a clear glass look; pale art gets darkened.
 */
fun tintAlpha(brightness: Float): Float {
    val amount = ((brightness - 0.5f) / 0.4f).coerceIn(0f, 1f)
    return LIGHTEST + (DARKEST - LIGHTEST) * amount
}

/**
 * Brightness of the bright parts of an image: the 75th percentile of its pixels' luma,
 * so that a mostly dark cover with a few highlights still counts as dark.
 */
fun artBrightness(argb: IntArray): Float {
    if (argb.isEmpty()) return 0f
    val luma = FloatArray(argb.size) {
        val c = argb[it]
        (0.2126f * (c shr 16 and 0xFF) + 0.7152f * (c shr 8 and 0xFF) + 0.0722f * (c and 0xFF)) / 255f
    }
    luma.sort()
    return luma[(luma.size - 1) * 3 / 4]
}
