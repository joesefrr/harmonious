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
 * How much black to lay over the whole background so that white text straight on it stays
 * readable: enough to bring art of this [brightness] down to where white reaches 4.5:1.
 */
fun shadeAlpha(brightness: Float): Float =
    maxOf(brightness * 0.5f, 1f - READABLE / maxOf(brightness, READABLE)).coerceIn(0f, 0.6f)

private const val READABLE = 0.42f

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

/**
 * A colour to stand for an image: the average of its pixels, favouring colourful ones over grey,
 * black and white, then darkened as far as white text needs.
 */
fun artColor(argb: IntArray): Int {
    var red = 0f
    var green = 0f
    var blue = 0f
    var total = 0f
    for (c in argb) {
        val r = (c shr 16 and 0xFF) / 255f
        val g = (c shr 8 and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        val chroma = maxOf(r, g, b) - minOf(r, g, b)
        val weight = 0.02f + chroma * chroma
        red += r * weight
        green += g * weight
        blue += b * weight
        total += weight
    }
    if (total == 0f) return 0xFF202020.toInt()
    val strongest = maxOf(red, green, blue) / total
    val scale = if (strongest > MAX_CHANNEL) MAX_CHANNEL / strongest else 1f
    fun channel(sum: Float) = (sum / total * scale * 255).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)
}

private const val MAX_CHANNEL = 0.6f
