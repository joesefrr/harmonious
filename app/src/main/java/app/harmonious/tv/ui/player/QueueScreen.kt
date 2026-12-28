package app.harmonious.tv.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.IconAction
import app.harmonious.tv.ui.components.Icons
import app.harmonious.tv.ui.components.Panel
import app.harmonious.tv.ui.components.TextSize
import app.harmonious.tv.ui.library.Cover
import app.harmonious.tv.ui.library.PlayerViewModel

/** Every queued song: OK on one plays it, and the buttons beside it move or remove it. */
@Composable
fun ColumnScope.QueueScreen(glass: Glass, player: PlayerViewModel) {
    val queue = player.queue
    val current = (player.nowPlaying?.track ?: 1) - 1
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (current - 2).coerceAtLeast(0))
    // The row to focus once the queue has this many songs: the current one at first, then after a removal
    // whichever took the removed one's place.
    var focusNext by remember { mutableStateOf<Pair<Int, Int>?>(current to queue.size) }

    var removed by remember { mutableStateOf(false) }

    /** Moves a song, scrolling only as far as is needed to keep it in view. */
    fun move(from: Int, to: Int) {
        if (to !in queue.indices) return
        val first = list.firstVisibleItemIndex
        val shown = list.layoutInfo.visibleItemsInfo.size
        val target = when {
            to <= first -> (to - 1).coerceAtLeast(0)
            to >= first + shown - 2 -> (to - shown + 3).coerceAtLeast(0)
            else -> first
        }
        // Without this the list would follow whichever row was at the top.
        list.requestScrollToItem(target, if (target == first) list.firstVisibleItemScrollOffset else 0)
        player.move(from, to)
    }

    Text("Queue · ${queue.size} song${if (queue.size == 1) "" else "s"}", color = Color.White, fontSize = 24.sp)

    glass.Panel(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(queue, key = { _, entry -> entry.key }) { index, entry ->
                val row = remember { FocusRequester() }
                val remove = remember { FocusRequester() }
                LaunchedEffect(focusNext, index, queue.size) {
                    if (focusNext == index to queue.size) {
                        if (removed) remove.requestFocus() else row.requestFocus()
                        focusNext = null
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ListItem(
                        selected = false,
                        onClick = { player.playAt(index) },
                        modifier = Modifier.weight(1f).focusRequester(row),
                        colors = ListItemDefaults.colors(
                            contentColor = Color.White,
                            focusedContainerColor = Color.White,
                            focusedContentColor = Color.Black,
                        ),
                        scale = ListItemDefaults.scale(focusedScale = 1.02f),
                        leadingContent = { Cover(entry.artUrl, entry.title, 44.dp) },
                        headlineContent = { Text(entry.title, fontSize = TextSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            val state = if (index == current) "Now playing · " else ""
                            Text(state + entry.artist, fontSize = TextSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                    )
                    IconAction(Icons.Up, "Move up", { move(index, index - 1) })
                    IconAction(Icons.Down, "Move down", { move(index, index + 1) })
                    IconAction(
                        Icons.Remove,
                        "Remove",
                        {
                            val left = queue.size - 1
                            removed = true
                            focusNext = index.coerceAtMost(left - 1) to left
                            player.remove(index)
                        },
                        Modifier.focusRequester(remove),
                    )
                }
            }
        }
    }
}
