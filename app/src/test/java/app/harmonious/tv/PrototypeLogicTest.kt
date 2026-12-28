package app.harmonious.tv

import app.harmonious.tv.glass.GlassTier
import app.harmonious.tv.perf.FrameStats
import org.junit.Assert.assertEquals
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
    fun frameStatsHandleNoFrames() {
        assertEquals(0, FrameStats.of(emptyList(), 16.7f).frames)
    }
}
