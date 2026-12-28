package app.harmonious.tv.glass

/** How much of the liquid glass effect to draw, cheapest first. */
enum class GlassTier(val label: String, val minSdk: Int) {
    /** Tint over pre-blurred art. No per-frame blur. */
    FROSTED("Frosted", 28),

    /** Real-time backdrop blur (RenderEffect). */
    BLUR("Blur", 31),

    /** Blur plus edge refraction and highlights (AGSL RuntimeShader). */
    LIQUID("Liquid", 33);

    companion object {
        fun supported(sdk: Int): List<GlassTier> = entries.filter { sdk >= it.minSdk }

        fun best(sdk: Int): GlassTier = supported(sdk).lastOrNull() ?: FROSTED
    }
}
