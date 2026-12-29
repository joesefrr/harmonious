package app.harmonious.tv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.tv.material3.Text
import app.harmonious.tv.data.VisualizerStyle
import app.harmonious.tv.playback.AudioTap
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.IconAction
import app.harmonious.tv.ui.components.Icons
import app.harmonious.tv.ui.components.ModeAction
import app.harmonious.tv.ui.components.Panel
import app.harmonious.tv.ui.components.PillAction
import app.harmonious.tv.ui.components.SeekBar
import app.harmonious.tv.ui.components.TextSize
import app.harmonious.tv.ui.library.Cover
import app.harmonious.tv.ui.library.FavoriteAction
import app.harmonious.tv.ui.library.LibraryViewModel
import app.harmonious.tv.ui.library.NowPlaying
import app.harmonious.tv.ui.library.Opener
import app.harmonious.tv.ui.library.PlayerViewModel
import app.harmonious.tv.ui.library.time

/** The full-screen player: the cover or the lyrics, what is playing, where it is and the controls. */
@Composable
fun ColumnScope.NowPlayingScreen(glass: Glass, art: Int, library: LibraryViewModel, player: PlayerViewModel) {
    val playing = player.nowPlaying ?: return
    val playFocus = remember { FocusRequester() }
    val lyricsFocus = remember { FocusRequester() }
    val lyrics = library.showLyrics
    val queueFocus = remember { FocusRequester() }
    var entered by remember { mutableStateOf(false) }
    // Opening the player starts on Play. Switching the lyrics rebuilds the controls, so focus goes back to that button.
    LaunchedEffect(lyrics) {
        // Back from the queue, focus returns to its button.
        val fromQueue = library.refocus == Opener.QUEUE
        if (fromQueue) library.refocus = null
        (if (entered) lyricsFocus else if (fromQueue) queueFocus else playFocus).requestFocus()
        entered = true
    }
    LaunchedEffect(playing.id) { library.checkFavorite(playing.id) }
    val toggleLyrics = { library.showLyrics = !lyrics }
    val addSimilar = { player.addSimilar(library::similarSongs) }
    val style = library.visualizer
    // Said aloud, as nothing moves to show the change while the music is paused.
    val nextStyle = {
        library.nextVisualizer()
        player.say("Visualizer: ${library.visualizer.label}")
    }

    DisposableEffect(style) {
        AudioTap.listening = style != VisualizerStyle.OFF
        onDispose { AudioTap.listening = false }
    }
    val levels = if (style == VisualizerStyle.OFF) null else rememberLevels(playing.playing)
    // Glow lights the whole screen in both views; bars run along the bottom of the one without lyrics.
    DisposableEffect(levels, style, lyrics, art) {
        val colors = glowColors(art)
        glass.backdrop.light = when {
            levels == null -> null
            style == VisualizerStyle.GLOW -> { screen -> with(levels) { glow(colors, screen) } }
            style == VisualizerStyle.BARS && !lyrics -> { screen ->
                with(levels) {
                    val side = 48.dp.toPx()
                    bars(side, screen.width - side * 2, screen.height - 8.dp.toPx(), 66.dp.toPx(), 0.55f)
                }
            }
            else -> null
        }
        onDispose { glass.backdrop.light = null }
    }

    if (lyrics) {
        // The words get the top of the screen, with the controls in a bar below them.
        LyricsPanel(glass, library, player, playing.id, Modifier.weight(1f).fillMaxWidth()) {
            // Faint, behind the words.
            if (levels != null) with(levels) {
                when (style) {
                    VisualizerStyle.BARS ->
                        bars(0f, size.width, size.height - 2.dp.toPx(), size.height * 0.36f, 0.2f)
                    VisualizerStyle.RING ->
                        ring(center, size.height * 0.29f, size.height * 0.18f, 0.22f)
                    else -> Unit
                }
            }
        }
        glass.Panel(Modifier.fillMaxWidth().padding(top = 4.dp), padding = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Time(time(playing.positionMs))
                    Seek(playing, player, playFocus, Modifier.weight(1f))
                    if (playing.buffering) Time("Loading…")
                    Time(time(playing.durationMs))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(playing.artUrl, playing.title, 52.dp)
                        Column {
                            Text(playing.title, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Line(listOf(playing.artist, playing.album).filter { it.isNotEmpty() }.joinToString(" · "), 14)
                        }
                    }
                    Transport(playing, player, playFocus)
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        FavoriteAction(playing.id, library, player)
                        ModeAction(Icons.Lyrics, "Hide lyrics", true, toggleLyrics, Modifier.focusRequester(lyricsFocus))
                        IconAction(Icons.Queue, "Queue", library::showQueue, Modifier.focusRequester(queueFocus))
                        IconAction(Icons.AddSimilar, "Add similar", addSimilar)
                        IconAction(Icons.Visualizer, "Visualizer: ${style.label}", nextStyle)
                    }
                }
            }
        }
    } else {
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (style == VisualizerStyle.RING) {
                // The cover turns round so that the bars can circle it, taking up the same room.
                Box(
                    Modifier.size(320.dp).drawBehind {
                        if (levels != null) with(levels) { ring(center, 130.dp.toPx(), 56.dp.toPx(), 0.7f) }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Cover(playing.artUrl, playing.title, 236.dp, Modifier.clip(CircleShape))
                }
            } else {
                Cover(playing.artUrl, playing.title, 320.dp)
            }
            glass.Panel(Modifier.weight(1f), padding = 24.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(playing.title, color = Color.White, fontSize = 30.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Line(playing.artist, 19)
                    Line(playing.album, 16)
                    Line("Track ${playing.track} of ${playing.trackCount}", 14)
                    Column {
                        Seek(playing, player, playFocus)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Time(time(playing.positionMs))
                            if (playing.buffering) Time("Loading…")
                            Time(time(playing.durationMs))
                        }
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Transport(playing, player, playFocus)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.18f)))
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    ) {
                        val favorite = library.favorites[playing.id] == true
                        PillAction(
                            if (favorite) Icons.Favorite else Icons.FavoriteOff,
                            "Favorite",
                            { library.toggleFavorite(playing.id) { player.say("Couldn't change that favorite on the server.") } },
                        )
                        PillAction(Icons.Lyrics, "Lyrics", toggleLyrics, Modifier.focusRequester(lyricsFocus))
                        PillAction(Icons.Queue, "Queue", library::showQueue, Modifier.focusRequester(queueFocus))
                        PillAction(Icons.AddSimilar, "Add similar", addSimilar)
                        PillAction(Icons.Visualizer, "Visualizer", nextStyle)
                    }
                }
            }
        }
    }
}

/** The playback controls, the same in both layouts. */
@Composable
private fun Transport(playing: NowPlaying, player: PlayerViewModel, playFocus: FocusRequester) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        ModeAction(
            Icons.Shuffle,
            if (playing.shuffled) "Shuffle on" else "Shuffle off",
            playing.shuffled,
            player::toggleShuffle,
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
        ModeAction(
            if (playing.repeat == Player.REPEAT_MODE_ONE) Icons.RepeatOne else Icons.Repeat,
            when (playing.repeat) {
                Player.REPEAT_MODE_ONE -> "Repeat this song"
                Player.REPEAT_MODE_ALL -> "Repeat the queue"
                else -> "Repeat off"
            },
            playing.repeat != Player.REPEAT_MODE_OFF,
            player::cycleRepeat,
        )
    }
}

/** The seek bar; down from it lands on Play. */
@Composable
private fun Seek(playing: NowPlaying, player: PlayerViewModel, playFocus: FocusRequester, modifier: Modifier = Modifier) {
    SeekBar(
        playing.positionMs,
        playing.durationMs,
        player::seekBy,
        player::togglePlay,
        modifier.focusProperties { down = playFocus },
    )
}

@Composable
private fun Time(text: String) {
    Text(text, color = Color.White, fontSize = TextSize.caption)
}

@Composable
private fun Line(text: String, size: Int) {
    if (text.isEmpty()) return
    Text(text, color = Color.White.copy(alpha = 0.85f), fontSize = size.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
