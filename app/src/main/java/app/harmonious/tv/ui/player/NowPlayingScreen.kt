package app.harmonious.tv.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.tv.material3.Text
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.IconAction
import app.harmonious.tv.ui.components.Icons
import app.harmonious.tv.ui.components.Panel
import app.harmonious.tv.ui.components.SeekBar
import app.harmonious.tv.ui.library.Cover
import app.harmonious.tv.ui.library.FavoriteAction
import app.harmonious.tv.ui.library.LibraryViewModel
import app.harmonious.tv.ui.library.NowPlaying
import app.harmonious.tv.ui.library.PlayerViewModel
import app.harmonious.tv.ui.library.time

/** The full-screen player: the cover, what is playing, where it is and the controls. */
@Composable
fun ColumnScope.NowPlayingScreen(glass: Glass, library: LibraryViewModel, player: PlayerViewModel) {
    val playing = player.nowPlaying ?: return
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { playFocus.requestFocus() }
    LaunchedEffect(playing.id) { library.checkFavorite(playing.id) }
    val lyrics = library.showLyrics

    Row(
        Modifier.weight(1f).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (lyrics) 24.dp else 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The words take the cover's place; its colours are still behind everything.
        if (lyrics) {
            LyricsPanel(glass, library, player, playing.id, Modifier.weight(1f).fillMaxHeight())
        } else {
            Cover(playing.artUrl, playing.title, 320.dp)
        }
        glass.Panel(if (lyrics) Modifier.width(460.dp) else Modifier.weight(1f), padding = 24.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(playing.title, color = Color.White, fontSize = 30.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Line(playing.artist, 19)
                Line(playing.album, 16)
                Line("Track ${playing.track} of ${playing.trackCount}", 13)
                Progress(playing, player::seekBy, player::togglePlay)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconAction(
                        Icons.Shuffle,
                        if (playing.shuffled) "Shuffle on" else "Shuffle off",
                        player::toggleShuffle,
                        on = playing.shuffled,
                    )
                    IconAction(Icons.Previous, "Previous", player::previous)
                    IconAction(
                        if (playing.playing) Icons.Pause else Icons.Play,
                        if (playing.playing) "Pause" else "Play",
                        player::togglePlay,
                        Modifier.focusRequester(playFocus),
                        size = 60.dp,
                    )
                    IconAction(Icons.Next, "Next", player::next)
                    IconAction(
                        if (playing.repeat == Player.REPEAT_MODE_ONE) Icons.RepeatOne else Icons.Repeat,
                        when (playing.repeat) {
                            Player.REPEAT_MODE_ONE -> "Repeat this song"
                            Player.REPEAT_MODE_ALL -> "Repeat the queue"
                            else -> "Repeat off"
                        },
                        player::cycleRepeat,
                        on = playing.repeat != Player.REPEAT_MODE_OFF,
                    )
                    FavoriteAction(playing.id, library, player)
                    IconAction(
                        Icons.Lyrics,
                        if (lyrics) "Hide lyrics" else "Show lyrics",
                        { library.showLyrics = !lyrics },
                        on = lyrics,
                    )
                    IconAction(Icons.Queue, "Queue", library::showQueue)
                }
            }
        }
    }
}

@Composable
private fun Line(text: String, size: Int) {
    if (text.isEmpty()) return
    Text(text, color = Color.White.copy(alpha = 0.85f), fontSize = size.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The seek bar with the time so far and the song's length under it. */
@Composable
private fun Progress(playing: NowPlaying, seekBy: (Long) -> Unit, togglePlay: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SeekBar(playing.positionMs, playing.durationMs, seekBy, togglePlay)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(time(playing.positionMs), color = Color.White, fontSize = 13.sp)
            if (playing.buffering) Text("Loading…", color = Color.White, fontSize = 13.sp)
            Text(time(playing.durationMs), color = Color.White, fontSize = 13.sp)
        }
    }
}
