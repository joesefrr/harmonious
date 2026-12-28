package app.harmonious.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.IconAction
import app.harmonious.tv.ui.components.Icons
import app.harmonious.tv.ui.components.Panel
import app.harmonious.tv.ui.components.SeekBar

/** Stays at the bottom of every library screen while there is something to play. */
@Composable
fun Glass.MiniPlayer(player: PlayerViewModel, focus: FocusRequester, onOpen: () -> Unit) {
    val playing = player.nowPlaying ?: return
    Panel(Modifier.fillMaxWidth(), padding = 10.dp) {
        val bar = remember { FocusRequester() }
        // Down from a button reaches the bar too, and down from the bar comes back, as left and right seek there.
        val toBar = Modifier.focusProperties { down = bar }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The bar runs under the cover and title only, clear of the buttons.
            Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
                }
                SeekBar(
                    playing.positionMs,
                    playing.durationMs,
                    player::seekBy,
                    player::togglePlay,
                    Modifier.focusRequester(bar).focusProperties { down = focus },
                )
            }
            IconAction(Icons.Previous, "Previous", player::previous, toBar)
            IconAction(
                if (playing.playing) Icons.Pause else Icons.Play,
                if (playing.playing) "Pause" else "Play",
                player::togglePlay,
                toBar.focusRequester(focus),
            )
            IconAction(Icons.Next, "Next", player::next, toBar)
            IconAction(Icons.Expand, "Now playing", onOpen, toBar)
        }
    }
}

fun time(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1_000 % 60)
