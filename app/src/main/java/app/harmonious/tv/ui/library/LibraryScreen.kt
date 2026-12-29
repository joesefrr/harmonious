package app.harmonious.tv.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.harmonious.tv.data.Kind
import app.harmonious.tv.data.LibraryItem
import app.harmonious.tv.data.Session
import app.harmonious.tv.data.letterOf
import app.harmonious.tv.data.letters
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.GlassScreen
import app.harmonious.tv.ui.components.NavButton
import app.harmonious.tv.ui.components.Panel
import app.harmonious.tv.ui.components.ScreenArt
import app.harmonious.tv.ui.components.TextSize
import app.harmonious.tv.ui.components.rememberArtBackground
import app.harmonious.tv.ui.player.NowPlayingScreen
import app.harmonious.tv.ui.player.QueueScreen
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    background: ScreenArt,
    session: Session,
    player: PlayerViewModel,
    onSignOut: () -> Unit,
    onGlassTest: () -> Unit,
    library: LibraryViewModel = viewModel(),
) {
    LaunchedEffect(session) { library.open(session) }
    if (library.tabs.isEmpty()) return

    val screen = library.screens.last()
    val playerFocus = remember { FocusRequester() }
    BackHandler(enabled = library.screens.size > 1) { library.back() }

    val inPlayer = screen == Screen.NowPlaying || screen == Screen.Queue
    val nothingPlaying = player.nowPlaying == null
    LaunchedEffect(inPlayer, nothingPlaying) { if (inPlayer && nothingPlaying) library.closePlayer() }
    val art = rememberArtBackground(player.nowPlaying?.artUrl, background)
    val bannerArt = rememberArtBackground(library.featured?.song?.track?.artUrl, background)
    // The home screen scrolls its rows out to the edges, so it pads itself.
    val side = if (screen == Screen.Home) 0.dp else 48.dp
    val footer = Modifier.padding(horizontal = 48.dp - side)

    GlassScreen(if (inPlayer) art else bannerArt) { glass ->
        Column(
            // With no player under them, the home screen's rows run off the bottom edge.
            Modifier.fillMaxSize().padding(
                start = side,
                end = side,
                // The home screen keeps its top margin inside what scrolls.
                top = if (screen == Screen.Home) 0.dp else 27.dp,
                bottom = if (screen == Screen.Home && player.nowPlaying == null) 0.dp else 27.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val right = playerFocus.takeIf { player.nowPlaying != null }
            when (screen) {
                Screen.Home -> Home(glass, library, player)
                Screen.Library -> Browse(glass, library, player, right)
                Screen.Settings -> Settings(glass, library, session, onSignOut, onGlassTest)
                is Screen.Detail -> Detail(glass, screen, library, player, right)
                Screen.Search -> Search(glass, library, player, right)
                Screen.NowPlaying -> NowPlayingScreen(glass, art.color, library, player)
                Screen.Queue -> QueueScreen(glass, player)
            }
            player.notice?.let { Text(it, footer, color = Color.White, fontSize = 14.sp) }
            player.error?.let { Text(it, footer, color = Color(0xFFFFB4AB), fontSize = 14.sp) }
            if (!inPlayer) Box(footer) { glass.MiniPlayer(library, player, playerFocus) }
        }
        library.menuFor?.let { QueueMenu(it, library, player) }
    }
}

/** Opens what was chosen; a song plays, followed by the songs after it in [following]. */
fun choose(item: LibraryItem, following: List<LibraryItem>, library: LibraryViewModel, player: PlayerViewModel) {
    if (item.kind == Kind.SONG) player.play(following.mapNotNull { it.track }) else library.show(item)
}

@Composable
private fun ColumnScope.Browse(glass: Glass, library: LibraryViewModel, player: PlayerViewModel, right: FocusRequester?) {
    val tab = library.tab
    val state = library.tabs.getValue(tab)

    // With nothing to list, focus has to start on the top bar.
    // Past the first row the navigation makes way for the list. Moving back up brings it back, and
    // going to the player leaves things as they are.
    var inList by remember { mutableStateOf(false) }
    // Back from further down a list returns to its tab before it leaves the library.
    val scope = rememberCoroutineScope()
    val tabFocus = remember { FocusRequester() }
    var toTab by remember { mutableStateOf(false) }
    BackHandler(enabled = inList && state.focused > 0) {
        inList = false
        state.focused = 0
        scope.launch { state.scroll.scrollToItem(0) }
        toTab = true
    }
    LaunchedEffect(toTab) {
        if (!toTab) return@LaunchedEffect
        tabFocus.requestFocus()
        toTab = false
    }
    val leftList = Modifier.onFocusChanged { if (it.hasFocus) inList = false }
    if (!inList || state.focused == 0) {
        TopBar(library, player, leftList, takeFocus = state.items.total == 0)

        Row(leftList, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tab.entries.forEach {
                NavButton(
                    it.label,
                    { library.select(it) },
                    if (it == tab) Modifier.focusRequester(tabFocus) else Modifier,
                    current = it == tab,
                )
            }
        }
    }

    val lettered = tab != Tab.PLAYLISTS && tab != Tab.FAVORITES
    val letterFocus = remember { letters.associateWith { FocusRequester() } }
    if (lettered) {
        val row = { letterOf(state.items[state.focused]?.title.orEmpty()) }
        LetterBar(state.items.total, letterFocus, row, library::jumpTo, leftList)
    }

    glass.Panel(Modifier.weight(1f).fillMaxWidth().onFocusChanged { if (it.hasFocus) inList = true }) {
        val empty = if (tab == Tab.FAVORITES) {
            "No favorites yet. Mark music as a favorite in Jellyfin and it shows up here."
        } else {
            "No ${tab.label.lowercase()} on this server."
        }
        // Left goes straight to the letter the row is listed under.
        val left: ((LibraryItem) -> FocusRequester)? =
            if (lettered) { item -> letterFocus.getValue(letterOf(item.title)) } else null
        // Artists have no play or shuffle, on their tab or among the favorites.
        val actions = { index: Int, item: LibraryItem ->
            if (item.kind == Kind.ARTIST) {
                null
            } else {
                RowActions(
                    onPlay = {
                        player.playWhenReady(shuffle = false, done = "Playing from ${item.title}, in order") {
                            library.songsInOrder(tab, index)
                        }
                    },
                    onShuffle = {
                        player.playWhenReady(shuffle = true, done = "Shuffling, starting with ${item.title}") {
                            library.songsShuffled(tab, item)
                        }
                    },
                )
            }
        }
        PagedColumn(state, empty, right, library::openMenu, left, actions) { index, item ->
            when {
                item.kind != Kind.SONG -> library.show(item)
                tab == Tab.SONGS -> library.songsFrom(index) { player.play(it) }
                // The favorite songs are queued together, so Previous can go back.
                else -> {
                    val before = (0 until index).mapNotNull { state.items[it]?.track }
                    player.play(before + state.items.loadedFrom(index).mapNotNull { it.track }, startAt = before.size)
                }
            }
        }
    }
}

/** Jumps the list to a letter; '#' goes back to the top. */
@Composable
private fun LetterBar(
    total: Int?,
    focus: Map<Char, FocusRequester>,
    current: () -> Char,
    onJump: (Char) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Coming up from the list lands on the letter of the row that was left.
    val enter = Modifier.focusProperties { onEnter = { focus[current()]?.requestFocus() } }.focusGroup()
    Row(modifier.fillMaxWidth().then(enter), verticalAlignment = Alignment.CenterVertically) {
        letters.forEach { letter ->
            Surface(
                onClick = { onJump(letter) },
                modifier = Modifier.weight(1f).height(26.dp).focusRequester(focus.getValue(letter)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Black.copy(alpha = 0.35f),
                    contentColor = Color.White,
                    focusedContainerColor = Color.White,
                    focusedContentColor = Color.Black,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.25f),
            ) {
                Text(letter.toString(), Modifier.fillMaxWidth().padding(top = 3.dp), textAlign = TextAlign.Center, fontSize = 14.sp)
            }
        }
        Text(
            total?.toString().orEmpty(),
            Modifier.padding(start = 12.dp),
            color = Color.White.copy(alpha = 0.85f),
            fontSize = TextSize.caption,
        )
    }
}
