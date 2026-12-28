package app.harmonious.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private const val SEEK_STEP_MS = 10_000L

/** How far the song is. Left and right seek while this has focus, repeating when held; OK plays or pauses. */
@Composable
fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    seekBy: (Long) -> Unit,
    togglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    Box(
        modifier
            .fillMaxWidth()
            .height(16.dp)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent {
                val down = it.type == KeyEventType.KeyDown
                when (it.key) {
                    Key.DirectionLeft -> if (down) seekBy(-SEEK_STEP_MS)
                    Key.DirectionRight -> if (down) seekBy(SEEK_STEP_MS)
                    Key.DirectionCenter, Key.Enter -> if (!down) togglePlay()
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            .semantics { contentDescription = "Seek bar" },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Thicker when focused, so it is clear that left and right will seek.
        val thickness = if (focused) 12.dp else 5.dp
        Box(Modifier.fillMaxWidth().height(thickness).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)))
        Box(
            Modifier.fillMaxWidth(progress).height(thickness).clip(CircleShape)
                .background(if (focused) Color.White else Color.White.copy(alpha = 0.8f)),
        )
    }
}
