package app.harmonious.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.Panel

/** Stays at the bottom of every library screen while there is something to play. */
@Composable
fun Glass.MiniPlayer(player: PlayerViewModel, focus: FocusRequester) {
    val playing = player.nowPlaying ?: return
    Panel(Modifier.fillMaxWidth(), padding = 10.dp) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(playing.artUrl, playing.title, 48.dp)
            Column(Modifier.weight(1f)) {
                Text(playing.title, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${playing.artist} · track ${playing.track} of ${playing.trackCount} · " +
                        if (playing.buffering) "loading…" else "${time(playing.positionMs)} / ${time(playing.durationMs)}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
            Button(onClick = player::previous) { Text("Previous") }
            Button(onClick = player::togglePlay, modifier = Modifier.focusRequester(focus)) {
                Text(if (playing.playing) "Pause" else "Play")
            }
            Button(onClick = player::next) { Text("Next") }
        }
    }
}

private fun time(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1_000 % 60)
