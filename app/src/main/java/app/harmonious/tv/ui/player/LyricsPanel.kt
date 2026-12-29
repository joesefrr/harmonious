package app.harmonious.tv.ui.player

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.harmonious.tv.data.Lyrics
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.Panel
import app.harmonious.tv.ui.library.LibraryViewModel
import app.harmonious.tv.ui.library.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface Words {
    data object Loading : Words
    data object None : Words
    data object Failed : Words
    data class Found(val lyrics: Lyrics) : Words
}

/** The words of the song playing: timed ones follow it, others are scrolled with up and down. */
@Composable
fun LyricsPanel(
    glass: Glass,
    library: LibraryViewModel,
    player: PlayerViewModel,
    songId: String,
    modifier: Modifier,
    /** Draws behind the words, over the whole of their box. */
    behind: DrawScope.() -> Unit,
) {
    // Starts over for each song, so one song's words are never shown against another.
    key(songId) {
        val words by produceState<Words>(Words.Loading) {
            value = try {
                library.lyrics(songId)?.let { Words.Found(it) } ?: Words.None
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Words.Failed
            }
        }

        glass.Panel(modifier, padding = 0.dp) {
            Box(Modifier.matchParentSize().drawBehind(behind))
            Box(Modifier.padding(24.dp)) {
                when (val found = words) {
                    Words.Loading -> Note("Loading lyrics…")
                    Words.None -> Note("No lyrics for this song.")
                    Words.Failed -> Note("Couldn't load the lyrics from the server.")
                    is Words.Found ->
                        if (found.lyrics.synced) Following(found.lyrics, player) else Plain(found.lyrics)
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(text, color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp)
    }
}

@Composable
private fun Following(lyrics: Lyrics, player: PlayerViewModel) {
    val line by produceState(lyrics.lineAt(player.position()), lyrics) {
        while (true) {
            value = lyrics.lineAt(player.position())
            delay(100)
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(line) {
        // The line being sung sits in the middle; before the singing starts, the first line waits there.
        val index = line.coerceAtLeast(0)
        // Wait for the line to be measured at its larger size.
        withFrameNanos {}
        fun shown() = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        // A seek can land on a line that is off screen.
        if (shown() == null) list.scrollToItem(index)
        val item = shown() ?: return@LaunchedEffect
        val middle = (list.layoutInfo.viewportStartOffset + list.layoutInfo.viewportEndOffset) / 2f
        list.animateScrollBy(item.offset + item.size / 2f - middle)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().fadeEdges(),
            state = list,
            // Room above the first line and below the last, so that they can reach the middle too.
            contentPadding = PaddingValues(vertical = maxHeight / 2),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = false,
        ) {
            itemsIndexed(lyrics.lines) { index, lyric ->
                Text(
                    // A timed line with no words is a break in the singing.
                    lyric.text.ifEmpty { "♪" },
                    Modifier.fillMaxWidth(),
                    // The other lines stay back, but readable enough to sing ahead.
                    color = Color.White.copy(alpha = if (index == line) 1f else 0.4f),
                    fontSize = if (index == line) 30.sp else 22.sp,
                    lineHeight = if (index == line) 40.sp else 30.sp,
                    textAlign = TextAlign.Center,
                    fontWeight = if (index == line) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

/** Fades what is drawn into the top and bottom edges. */
private fun Modifier.fadeEdges(): Modifier =
    // Its own layer, so that only these lines are faded and not what is behind them.
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.14f to Color.Black,
                0.86f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun Plain(lyrics: Lyrics) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .onFocusChanged { focused = it.isFocused }
            .border(2.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(12.dp))
            .onKeyEvent {
                val step = when (it.key) {
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    else -> return@onKeyEvent false
                }
                if (it.type == KeyEventType.KeyDown) {
                    scope.launch { scroll.animateScrollBy(step * scroll.viewportSize / 3f) }
                }
                true
            }
            .focusable()
            .verticalScroll(scroll)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        lyrics.lines.forEach {
            Text(it.text, Modifier.fillMaxWidth(), color = Color.White, fontSize = 20.sp, textAlign = TextAlign.Center)
        }
    }
}
