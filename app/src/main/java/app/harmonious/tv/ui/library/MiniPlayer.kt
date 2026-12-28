package app.harmonious.tv.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.IconAction
import app.harmonious.tv.ui.components.Icons
import app.harmonious.tv.ui.components.Panel

/**
 * Stays at the bottom of every library screen while there is something to play. [compact] is one
 * line without the progress bar, to leave the lists more room.
 */
@Composable
fun Glass.MiniPlayer(player: PlayerViewModel, focus: FocusRequester, compact: Boolean, onOpen: () -> Unit) {
    val playing = player.nowPlaying ?: return
    // Coming in from the content always lands on Play/Pause.
    val enter = Modifier.focusProperties { onEnter = { focus.requestFocus() } }.focusGroup()
    Panel(Modifier.fillMaxWidth().then(enter), padding = 10.dp) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // The cover and title open the full player too.
                Surface(
                    onClick = onOpen,
                    modifier = Modifier.fillMaxWidth(),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                        focusedContainerColor = Color.White,
                        focusedContentColor = Color.Black,
                        pressedContainerColor = Color.White,
                        pressedContentColor = Color.Black,
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(playing.artUrl, playing.title, if (compact) 40.dp else 48.dp)
                        Column(Modifier.weight(1f)) {
                            Text(playing.title, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${playing.artist} · track ${playing.track} of ${playing.trackCount} · " +
                                    if (playing.buffering) "loading…" else "${time(playing.positionMs)} / ${time(playing.durationMs)}",
                                color = LocalContentColor.current.copy(alpha = 0.85f),
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                // Only shows how far the song is; seeking is left to the full player.
                if (!compact) Progress(playing.positionMs, playing.durationMs)
            }
            IconAction(Icons.Previous, "Previous", player::previous)
            IconAction(
                if (playing.playing) Icons.Pause else Icons.Play,
                if (playing.playing) "Pause" else "Play",
                player::togglePlay,
                Modifier.focusRequester(focus),
            )
            IconAction(Icons.Next, "Next", player::next)
            IconAction(Icons.Expand, "Now playing", onOpen)
        }
    }
}

@Composable
private fun Progress(positionMs: Long, durationMs: Long) {
    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f))) {
        Box(Modifier.fillMaxWidth(progress).height(5.dp).background(Color.White.copy(alpha = 0.8f)))
    }
}

fun time(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1_000 % 60)
