package app.harmonious.tv.ui.library

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.IconAction
import app.harmonious.tv.ui.components.Icons
import app.harmonious.tv.ui.components.Panel
import app.harmonious.tv.ui.components.TextSize

/**
 * Stays at the bottom of every library screen while there is something to play, one line high to
 * leave the screen above it room.
 */
@Composable
fun Glass.MiniPlayer(library: LibraryViewModel, player: PlayerViewModel, focus: FocusRequester) {
    val playing = player.nowPlaying ?: return
    val title = remember { FocusRequester() }
    val open = remember { FocusRequester() }
    LaunchedEffect(library.refocus) {
        val target = when (library.refocus) {
            Opener.MINI_TITLE -> title
            Opener.MINI_OPEN -> open
            else -> return@LaunchedEffect
        }
        target.requestFocus()
        library.refocus = null
    }
    // Coming in from the content lands on Play/Pause, except on the way back from the full player.
    val enter = Modifier.focusProperties {
        onEnter = { if (library.refocus == null) focus.requestFocus() }
    }.focusGroup()
    Panel(Modifier.fillMaxWidth().then(enter), padding = 10.dp) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(end = 12.dp)) {
                // The cover and title open the full player too.
                Surface(
                    onClick = { library.showNowPlaying(Opener.MINI_TITLE) },
                    modifier = Modifier.fillMaxWidth().focusRequester(title),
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
                        Cover(playing.artUrl, playing.title, 40.dp)
                        Column(Modifier.weight(1f)) {
                            Text(playing.title, fontSize = TextSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${playing.artist} · track ${playing.track} of ${playing.trackCount} · " +
                                    if (playing.buffering) "loading…" else "${time(playing.positionMs)} / ${time(playing.durationMs)}",
                                color = LocalContentColor.current.copy(alpha = 0.85f),
                                fontSize = TextSize.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            IconAction(Icons.Previous, "Previous", player::previous)
            IconAction(
                if (playing.playing) Icons.Pause else Icons.Play,
                if (playing.playing) "Pause" else "Play",
                player::togglePlay,
                Modifier.focusRequester(focus),
            )
            IconAction(Icons.Next, "Next", player::next)
            IconAction(Icons.Expand, "Now playing", { library.showNowPlaying(Opener.MINI_OPEN) }, Modifier.focusRequester(open))
        }
    }
}

fun time(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1_000 % 60)
