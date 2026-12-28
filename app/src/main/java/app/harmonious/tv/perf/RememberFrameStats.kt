package app.harmonious.tv.perf

import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

private const val WINDOW = 120

/** Stats over the most recent frames. Changing [key] starts a fresh measurement. */
@Composable
fun rememberFrameStats(key: Any): FrameStats {
    val activity = LocalActivity.current
    val durations = remember(key) { ArrayDeque<Float>() }
    var stats by remember(key) { mutableStateOf(FrameStats.of(emptyList(), 0f)) }

    DisposableEffect(activity, durations) {
        val window = activity?.window
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            durations.addLast(metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000f)
            if (durations.size > WINDOW) durations.removeFirst()
        }
        window?.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper()))
        onDispose { window?.removeOnFrameMetricsAvailableListener(listener) }
    }

    LaunchedEffect(durations) {
        @Suppress("DEPRECATION")
        val refreshRate = activity?.windowManager?.defaultDisplay?.refreshRate ?: 60f
        while (true) {
            delay(500)
            stats = FrameStats.of(durations.toList(), 1000f / refreshRate)
        }
    }
    return stats
}
