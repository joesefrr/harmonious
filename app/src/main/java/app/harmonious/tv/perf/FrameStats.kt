package app.harmonious.tv.perf

import kotlin.math.ceil

data class FrameStats(val frames: Int, val averageMs: Float, val p95Ms: Float, val slowPercent: Float) {
    companion object {
        /** Summarises frame durations; a frame over [budgetMs] counts as slow. */
        fun of(durationsMs: List<Float>, budgetMs: Float): FrameStats {
            if (durationsMs.isEmpty()) return FrameStats(0, 0f, 0f, 0f)
            val sorted = durationsMs.sorted()
            val p95 = sorted[ceil(sorted.size * 0.95).toInt() - 1]
            val slow = sorted.count { it > budgetMs }
            return FrameStats(sorted.size, sorted.average().toFloat(), p95, slow * 100f / sorted.size)
        }
    }
}
