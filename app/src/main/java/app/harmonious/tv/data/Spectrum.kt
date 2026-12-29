package app.harmonious.tv.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** How the player's visualizer looks; its button steps through these in order. */
enum class VisualizerStyle(val label: String) {
    OFF("Off"), BARS("Bars"), RING("Ring"), GLOW("Glow");

    fun next() = entries[(ordinal + 1) % entries.size]

    companion object {
        fun named(name: String?) = entries.firstOrNull { it.name == name } ?: OFF
    }
}

/**
 * The last [capacity] samples the player has produced, each findable by the time it is heard.
 * Sound is produced ahead of being heard, so what is wanted is rarely the newest.
 * Written on the playback thread and read on the main one.
 */
class SampleHistory(private val capacity: Int) {
    private val samples = FloatArray(capacity)
    private var written = 0L
    private var endUs = 0L
    private var sampleRate = 0

    @Synchronized
    fun clear() {
        written = 0
    }

    /** Adds [count] samples of [chunk], which start at [startUs]. */
    @Synchronized
    fun write(chunk: FloatArray, count: Int, startUs: Long, rate: Int) {
        if (rate != sampleRate) written = 0
        sampleRate = rate
        for (i in 0 until count) samples[((written + i) % capacity).toInt()] = chunk[i]
        written += count
        endUs = startUs + count * 1_000_000L / rate
    }

    /**
     * Fills [window] with the samples leading up to [timeUs] and returns their rate, or 0 if they
     * aren't all held.
     */
    @Synchronized
    fun read(timeUs: Long, window: FloatArray): Int {
        if (sampleRate == 0) return 0
        val behind = max(0L, (endUs - timeUs) * sampleRate / 1_000_000)
        val to = written - behind
        val from = to - window.size
        if (from < 0 || from < written - capacity) return 0
        for (i in window.indices) window[i] = samples[((from + i) % capacity).toInt()]
        return sampleRate
    }
}

/** Turns a stretch of sound into how loud each of [bands] frequency ranges is, from 0 to 1. */
class Spectrum(val bands: Int) {
    private val real = FloatArray(SIZE)
    private val imaginary = FloatArray(SIZE)
    private val strength = FloatArray(SIZE / 2)
    private val hann = FloatArray(SIZE) { (0.5 - 0.5 * cos(2 * PI * it / (SIZE - 1))).toFloat() }
    private val cosines = FloatArray(SIZE / 2) { cos(2 * PI * it / SIZE).toFloat() }
    private val sines = FloatArray(SIZE / 2) { (-sin(2 * PI * it / SIZE)).toFloat() }

    /** [window] holds [SIZE] samples between -1 and 1; [out] gets a level for each band, bass first. */
    fun analyze(window: FloatArray, rate: Int, out: FloatArray) {
        for (i in 0 until SIZE) {
            real[i] = window[i] * hann[i]
            imaginary[i] = 0f
        }
        transform()
        // Scaled so that a full-volume tone comes to 1.
        for (i in strength.indices) strength[i] = sqrt(real[i] * real[i] + imaginary[i] * imaginary[i]) * 4 / SIZE

        val binHz = rate.toFloat() / SIZE
        for (band in 0 until bands) {
            val low = edge(band)
            val high = edge(band + 1)
            val middle = sqrt(low * high)
            // The lowest bands are narrower than the transform can tell apart, so read between two bins.
            val at = (middle / binHz).coerceIn(0f, SIZE / 2 - 2f)
            var peak = strength[at.toInt()] + (strength[at.toInt() + 1] - strength[at.toInt()]) * (at - at.toInt())
            var bin = (low / binHz).toInt() + 1
            while (bin < strength.size && bin * binHz < high) peak = max(peak, strength[bin++])
            // Music is weaker the higher it goes; lift the top so that it moves too.
            val decibels = 20 * log10(max(peak, 1e-6f)) + TILT * max(0f, log2(middle / TILT_FROM))
            out[band] = ((decibels - FLOOR) / (CEILING - FLOOR)).coerceIn(0f, 1f)
        }
    }

    /** Bands cover equal steps of pitch rather than of frequency, as hearing does. */
    private fun edge(band: Int) = LOWEST * (HIGHEST / LOWEST).pow(band.toFloat() / bands)

    /** A fast Fourier transform of [real] and [imaginary], in place. */
    private fun transform() {
        var j = 0
        for (i in 1 until SIZE) {
            var bit = SIZE shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                real[i] = real[j].also { real[j] = real[i] }
                imaginary[i] = imaginary[j].also { imaginary[j] = imaginary[i] }
            }
        }
        var half = 1
        while (half < SIZE) {
            val step = SIZE / (half * 2)
            for (start in 0 until SIZE step half * 2) {
                for (k in 0 until half) {
                    val a = start + k
                    val b = a + half
                    val turnedReal = real[b] * cosines[k * step] - imaginary[b] * sines[k * step]
                    val turnedImaginary = real[b] * sines[k * step] + imaginary[b] * cosines[k * step]
                    real[b] = real[a] - turnedReal
                    imaginary[b] = imaginary[a] - turnedImaginary
                    real[a] += turnedReal
                    imaginary[a] += turnedImaginary
                }
            }
            half *= 2
        }
    }

    companion object {
        const val SIZE = 2048
        private const val LOWEST = 40f
        private const val HIGHEST = 14_000f
        private const val TILT = 3f
        private const val TILT_FROM = 200f
        private const val FLOOR = -54f
        private const val CEILING = -6f
    }
}
