package app.harmonious.tv

import app.harmonious.tv.data.SampleHistory
import app.harmonious.tv.data.Spectrum
import app.harmonious.tv.data.VisualizerStyle
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualizerTest {
    private val rate = 44_100

    private fun tone(hz: Float) =
        FloatArray(Spectrum.SIZE) { (0.5 * sin(2 * PI * hz * it / rate)).toFloat() }

    private fun levels(window: FloatArray) = FloatArray(48).also { Spectrum(48).analyze(window, rate, it) }

    private fun loudest(levels: FloatArray) = levels.indices.maxBy { levels[it] }

    @Test
    fun theButtonStepsThroughTheStylesAndBackToOff() {
        val seen = generateSequence(VisualizerStyle.OFF) { it.next() }.take(5).map { it.label }.toList()
        assertEquals(listOf("Off", "Bars", "Ring", "Glow", "Off"), seen)
    }

    @Test
    fun anUnknownRememberedStyleIsOff() {
        assertEquals(VisualizerStyle.OFF, VisualizerStyle.named(null))
        assertEquals(VisualizerStyle.OFF, VisualizerStyle.named("WAVES"))
        assertEquals(VisualizerStyle.GLOW, VisualizerStyle.named("GLOW"))
    }

    @Test
    fun silenceIsLevelNothing() {
        assertTrue(levels(FloatArray(Spectrum.SIZE)).all { it == 0f })
    }

    @Test
    fun higherTonesShowFurtherAlong() {
        val bass = loudest(levels(tone(80f)))
        val middle = loudest(levels(tone(1_000f)))
        val treble = loudest(levels(tone(8_000f)))
        assertTrue("$bass, $middle, $treble", bass < 11 && middle in 20..34 && treble > 38)
    }

    @Test
    fun samplesAreFoundByTheTimeTheyAreHeard() {
        val history = SampleHistory(100)
        // Ten samples a second, numbered from 0.
        history.write(FloatArray(30) { it.toFloat() }, 30, 5_000_000, 10)
        val window = FloatArray(4)

        assertEquals(10, history.read(7_000_000, window))
        assertEquals(listOf(16f, 17f, 18f, 19f), window.toList())

        // Later than what has been written gives the newest.
        history.read(60_000_000, window)
        assertEquals(listOf(26f, 27f, 28f, 29f), window.toList())
    }

    @Test
    fun samplesThatAreGoneOrNotYetThereAreNotRead() {
        val history = SampleHistory(20)
        val window = FloatArray(4)
        assertEquals(0, history.read(0, window))

        history.write(FloatArray(30) { it.toFloat() }, 30, 0, 10)
        // Overwritten by newer ones.
        assertEquals(0, history.read(1_000_000, window))
        // Before the first was heard.
        assertEquals(0, history.read(0, window))

        history.clear()
        assertEquals(0, history.read(3_000_000, window))
    }
}
