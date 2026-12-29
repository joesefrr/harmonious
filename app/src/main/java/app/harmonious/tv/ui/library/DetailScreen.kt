package app.harmonious.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.harmonious.tv.data.Kind
import app.harmonious.tv.data.QUEUE_LIMIT
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.NavButton
import app.harmonious.tv.ui.components.Panel

/** An album's or playlist's tracks, or an artist's albums, under its cover. */
@Composable
fun ColumnScope.Detail(
    glass: Glass,
    screen: Screen.Detail,
    library: LibraryViewModel,
    player: PlayerViewModel,
    right: FocusRequester?,
) {
    val item = screen.item
    val items = screen.list.items
    if (item.kind != Kind.ARTIST) LaunchedEffect(item.id) { library.checkFavorite(item.id) }

    glass.Panel(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(item.artUrl, item.title, 96.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.title,
                        Modifier.weight(1f),
                        color = Color.White,
                        fontSize = 26.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    QuickActions(library, player)
                }
                val count = items.total?.let { total ->
                    val noun = if (item.kind == Kind.ARTIST) "album" else "track"
                    "$total $noun${if (total == 1) "" else "s"}"
                }
                Text(
                    listOfNotNull(item.subtitle.ifEmpty { null }, count).joinToString(" · "),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 15.sp,
                )
                // Under the title, as together they are too wide to sit beside it.
                if (item.kind != Kind.ARTIST) {
                    Row(
                        Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tracks = { items.loadedFrom(0).mapNotNull { it.track } }
                        NavButton("Play", { player.play(tracks(), shuffle = false) })
                        NavButton("Shuffle", {
                            val loaded = tracks()
                            if (loaded.isEmpty()) return@NavButton
                            if ((items.total ?: 0) > QUEUE_LIMIT) {
                                player.playWhenReady(shuffle = true, done = "Shuffling ${item.title}") {
                                    library.songsShuffled(item)
                                }
                            } else {
                                // Queued in order, so that turning shuffle off goes back to it.
                                player.play(loaded, startAt = loaded.indices.random(), shuffle = true)
                            }
                        })
                        NavButton("Play next", { player.playNext(tracks()) })
                        NavButton("Add to queue", { player.addToQueue(tracks()) })
                        FavoriteAction(item.id, library, player)
                    }
                }
            }
        }
    }

    glass.Panel(Modifier.weight(1f).fillMaxWidth()) {
        PagedColumn(screen.list, "Nothing here yet.", right, library::openMenu) { index, chosen ->
            if (chosen.kind == Kind.SONG) {
                // The whole album or playlist is queued, so Previous can go back.
                val all = (0 until index).mapNotNull { items[it]?.track }
                player.play(all + items.loadedFrom(index).mapNotNull { it.track }, startAt = all.size)
            } else {
                library.show(chosen)
            }
        }
    }
}
