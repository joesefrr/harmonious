package app.harmonious.tv

import app.harmonious.tv.glass.GlassTier
import app.harmonious.tv.glass.artBrightness
import app.harmonious.tv.glass.shadeAlpha
import app.harmonious.tv.glass.tintAlpha
import app.harmonious.tv.perf.FrameStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrototypeLogicTest {
    @Test
    fun glassTierFollowsAndroidVersion() {
        assertEquals(GlassTier.FROSTED, GlassTier.best(28))
        assertEquals(GlassTier.FROSTED, GlassTier.best(30))
        assertEquals(GlassTier.BLUR, GlassTier.best(31))
        assertEquals(GlassTier.LIQUID, GlassTier.best(33))
    }

    @Test
    fun frameStatsSummariseDurations() {
        val stats = FrameStats.of(List(19) { 10f } + 50f, budgetMs = 16.7f)
        assertEquals(20, stats.frames)
        assertEquals(12f, stats.averageMs, 0.001f)
        assertEquals(10f, stats.p95Ms, 0.001f)
        assertEquals(5f, stats.slowPercent, 0.001f)
    }

    @Test
    fun paleArtIsTintedDarker() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        assertEquals(0.60f, tintAlpha(artBrightness(IntArray(4) { white })), 0.001f)
        assertEquals(0.28f, tintAlpha(artBrightness(IntArray(4) { black })), 0.001f)
        // A single highlight doesn't make a dark cover count as bright.
        assertEquals(0f, artBrightness(intArrayOf(black, black, black, black, white)), 0.001f)
    }

    @Test
    fun frameStatsHandleNoFrames() {
        assertEquals(0, FrameStats.of(emptyList(), 16.7f).frames)
    }

    @Test
    fun `white text reaches 4 point 5 to 1 on the shaded background of any art`() {
        fun contrastWithWhite(srgb: Float): Double {
            val linear = Math.pow((srgb + 0.055) / 1.055, 2.4)
            return 1.05 / (linear + 0.05)
        }
        for (percent in 10..100 step 5) {
            val brightness = percent / 100f
            val shaded = brightness * (1 - shadeAlpha(brightness))
            assertTrue("brightness $brightness", contrastWithWhite(shaded) >= 4.5)
        }
    }
}

