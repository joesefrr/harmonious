package app.harmonious.tv.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.harmonious.tv.data.Featured
import app.harmonious.tv.data.Kind
import app.harmonious.tv.data.LibraryItem
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.NavButton
import app.harmonious.tv.ui.components.Panel
import kotlinx.coroutines.launch

private val SIDE = 48.dp
private val CARD = 130.dp
private val BANNER = 216.dp
private val PLACEHOLDER = Color.White.copy(alpha = 0.12f)

/** A banner with a song to play, above rows of covers. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ColumnScope.Home(glass: Glass, library: LibraryViewModel, player: PlayerViewModel) {
    val scope = rememberCoroutineScope()
    val scroll = library.homeScroll
    val featured = library.featured

    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Focus on the top bar or the banner shows the screen from the very top.
        Column(
            Modifier.onFocusChanged { if (it.hasFocus) scope.launch { scroll.animateScrollTo(0) } }
                .padding(top = 27.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // With no song for the banner, focus has to start up here.
            TopBar(
                library,
                Modifier.padding(horizontal = SIDE),
                takeFocus = library.homeTakeFocus && library.featuredKnown && featured == null,
            )
            if (featured != null) {
                Banner(glass, featured, library, player)
            } else if (!library.featuredKnown) {
                BannerPlaceholder(glass)
            }
        }

        HomeRow.entries.forEach { row ->
            val section = remember { BringIntoViewRequester() }
            Column(
                Modifier
                    .bringIntoViewRequester(section)
                    .onFocusChanged { if (it.hasFocus) scope.launch { section.bringIntoView() } },
            ) {
                Text(row.title, Modifier.padding(horizontal = SIDE), color = Color.White, fontSize = 17.sp)
                CardRow(row, library, player)
            }
        }
    }
}

@Composable
private fun Banner(glass: Glass, featured: Featured, library: LibraryViewModel, player: PlayerViewModel) {
    val play = remember { FocusRequester() }
    val album = remember { FocusRequester() }
    LaunchedEffect(library.homeTakeFocus) {
        if (!library.homeTakeFocus) return@LaunchedEffect
        val target = when (library.homeSpot) {
            HomeSpot.Play -> play
            HomeSpot.GoToAlbum -> album
            is HomeSpot.Row -> return@LaunchedEffect
        }
        target.requestFocus()
        library.homeTakeFocus = false
    }

    val song = featured.song
    val track = song.track ?: return
    glass.Panel(Modifier.padding(horizontal = SIDE).fillMaxWidth().height(BANNER), padding = 24.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(track.artUrl, song.title, 168.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (featured.favorite) "From your favorites" else "From your library",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                )
                Text(song.title, color = Color.White, fontSize = 32.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    song.subtitle,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NavButton(
                        "Play",
                        { player.play(listOf(track)) },
                        Modifier.focusRequester(play).onFocusChanged { if (it.isFocused) library.homeSpot = HomeSpot.Play },
                    )
                    featured.album?.let { from ->
                        NavButton(
                            "Go to album",
                            { library.show(from) },
                            Modifier.focusRequester(album)
                                .onFocusChanged { if (it.isFocused) library.homeSpot = HomeSpot.GoToAlbum },
                        )
                    }
                }
            }
        }
    }
}

/** The banner's shape while its song is fetched. */
@Composable
private fun BannerPlaceholder(glass: Glass) {
    glass.Panel(Modifier.padding(horizontal = SIDE).fillMaxWidth().height(BANNER), padding = 24.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(168.dp).background(PLACEHOLDER, RoundedCornerShape(8.dp)))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(320.dp, 32.dp).background(PLACEHOLDER, CircleShape))
                Box(Modifier.size(200.dp, 16.dp).background(PLACEHOLDER, CircleShape))
                Box(Modifier.padding(top = 14.dp).size(96.dp, 40.dp).background(PLACEHOLDER, CircleShape))
            }
        }
    }
}

/** A row of covers to come, laid out like [ItemCard] so that nothing moves when they arrive. */
@Composable
private fun RowPlaceholder() {
    LazyRow(
        contentPadding = PaddingValues(horizontal = SIDE, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        userScrollEnabled = false,
    ) {
        items(7) {
            Column(Modifier.width(CARD)) {
                Box(Modifier.size(CARD).background(PLACEHOLDER, RoundedCornerShape(12.dp)))
                // Blank text in the names' sizes keeps the row exactly as tall.
                Text(" ", Modifier.padding(top = 9.dp).width(96.dp).background(PLACEHOLDER), fontSize = 13.sp)
                Text(" ", Modifier.width(64.dp).background(PLACEHOLDER), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun CardRow(row: HomeRow, library: LibraryViewModel, player: PlayerViewModel) {
    val state = library.rows[row] ?: return
    val items = state.items
    // Only the first page is shown; the library has the rest.
    val shown = items.loadedFrom(0)
    val note = Modifier.padding(horizontal = SIDE, vertical = 12.dp)
    when {
        items.failed && items.total == null -> Row(
            note,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Couldn't load this from the server.", color = Color.White)
            NavButton("Try again", items::retry)
        }
        items.total == null -> RowPlaceholder()
        shown.isEmpty() -> Text(row.empty, note, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
        else -> LazyRow(
            state = state.scroll,
            contentPadding = PaddingValues(horizontal = SIDE, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(shown.size) { index ->
                val item = shown[index]
                val focus = remember { FocusRequester() }
                LaunchedEffect(library.homeTakeFocus) {
                    val here = library.homeSpot == HomeSpot.Row(row) && index == state.focused
                    if (library.homeTakeFocus && here) {
                        focus.requestFocus()
                        library.homeTakeFocus = false
                    }
                }
                ItemCard(
                    item,
                    onClick = {
                        if (item.kind == Kind.SONG) {
                            // The whole row is queued, so Previous can go back.
                            player.play(shown.mapNotNull { it.track }, startAt = index)
                        } else {
                            library.show(item)
                        }
                    },
                    onLongClick = { library.openMenu(item) },
                    modifier = Modifier.focusRequester(focus).onFocusChanged {
                        if (it.isFocused) {
                            library.homeSpot = HomeSpot.Row(row)
                            state.focused = index
                        }
                    },
                )
            }
        }
    }
}

/** A large cover with its name underneath; only the cover takes the focus ring. */
@Composable
private fun ItemCard(item: LibraryItem, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.width(CARD)) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier,
            shape = ClickableSurfaceDefaults.shape(shape),
            // The default surface is nearly white, which would hide the letter shown where there is no art.
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
                pressedContainerColor = Color.Transparent,
            ),
            border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = shape)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        ) {
            Box { Cover(item.artUrl, item.title, CARD) }
        }
        Text(
            item.title,
            Modifier.padding(top = 9.dp),
            color = Color.White,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            item.subtitle,
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
