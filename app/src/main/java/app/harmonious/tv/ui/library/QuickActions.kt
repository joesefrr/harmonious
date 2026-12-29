package app.harmonious.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import app.harmonious.tv.ui.components.IconAction
import app.harmonious.tv.ui.components.Icons

/** Play/Pause and the way to the player, at the top right of the home and library screens. */
@Composable
fun QuickActions(library: LibraryViewModel, player: PlayerViewModel, modifier: Modifier = Modifier) {
    val open = remember { FocusRequester() }
    LaunchedEffect(library.refocus) {
        if (library.refocus != Opener.TOP_OPEN) return@LaunchedEffect
        open.requestFocus()
        library.refocus = null
    }
    val current = player.nowPlaying
    val playing = current?.playing == true

    // Both are there also with nothing playing, so that focus never loses its place.
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconAction(
            if (playing) Icons.Pause else Icons.Play,
            if (playing) "Pause" else "Play",
            {
                if (player.nowPlaying != null) {
                    player.togglePlay()
                } else {
                    player.playWhenReady(shuffle = true, done = "Playing random songs from your library") {
                        library.randomSongs()
                    }
                }
            },
        )
        IconAction(
            Icons.Expand,
            "Now playing",
            {
                if (player.nowPlaying != null) {
                    library.showNowPlaying(Opener.TOP_OPEN)
                } else {
                    player.say("Nothing is playing yet.")
                }
            },
            Modifier.focusRequester(open),
        )
    }
}
