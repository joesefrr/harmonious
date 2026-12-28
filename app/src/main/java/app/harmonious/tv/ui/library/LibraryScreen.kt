package app.harmonious.tv.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.harmonious.tv.data.Kind
import app.harmonious.tv.data.LibraryItem
import app.harmonious.tv.data.Session
import app.harmonious.tv.data.letters
import app.harmonious.tv.ui.SampleAlbum
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.GlassScreen
import app.harmonious.tv.ui.components.Panel
import app.harmonious.tv.ui.components.rememberArtBackground
import app.harmonious.tv.ui.player.NowPlayingScreen
import app.harmonious.tv.ui.player.QueueScreen

@Composable
fun LibraryScreen(
    background: SampleAlbum,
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

    GlassScreen(if (inPlayer) art else background) { glass ->
        Column(
            Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val right = playerFocus.takeIf { player.nowPlaying != null }
            when (screen) {
                Screen.Home -> Home(glass, library, session, player, right, onSignOut, onGlassTest)
                is Screen.Detail -> Detail(glass, screen, library, player, right)
                Screen.Search -> Search(glass, library, player, right)
                Screen.NowPlaying -> NowPlayingScreen(glass, library, player)
                Screen.Queue -> QueueScreen(glass, player)
            }
            player.notice?.let { Text(it, color = Color.White, fontSize = 14.sp) }
            player.error?.let { Text(it, color = Color(0xFFFFB4AB), fontSize = 14.sp) }
            if (!inPlayer) glass.MiniPlayer(player, playerFocus, library::showNowPlaying)
        }
        library.menuFor?.let { QueueMenu(it, library, player) }
    }
}

/** Opens what was chosen; a song plays, followed by the songs after it in [following]. */
fun choose(item: LibraryItem, following: List<LibraryItem>, library: LibraryViewModel, player: PlayerViewModel) {
    if (item.kind == Kind.SONG) player.play(following.mapNotNull { it.track }) else library.show(item)
}

@Composable
private fun ColumnScope.Home(
    glass: Glass,
    library: LibraryViewModel,
    session: Session,
    player: PlayerViewModel,
    right: FocusRequester?,
    onSignOut: () -> Unit,
    onGlassTest: () -> Unit,
) {
    val tab = library.tab
    val state = library.tabs.getValue(tab)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Tab.entries.forEach {
            Button(
                onClick = { library.select(it) },
                // The chosen tab stays filled while focus is elsewhere.
                colors = if (it == tab) {
                    ButtonDefaults.colors(containerColor = Color.White, contentColor = Color.Black)
                } else {
                    ButtonDefaults.colors(containerColor = Color.White.copy(alpha = 0.18f), contentColor = Color.White)
                },
            ) { Text(it.label) }
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = library::showSearch) { Text("Search") }
        Button(onClick = { library.open(session, again = true) }) { Text("Reload") }
        Button(onClick = onGlassTest) { Text("Glass test") }
        Button(onClick = onSignOut) { Text("Sign out") }
    }

    if (tab != Tab.PLAYLISTS && tab != Tab.FAVORITES) LetterBar(state.items.total, library::jumpTo)

    glass.Panel(Modifier.weight(1f).fillMaxWidth()) {
        val empty = if (tab == Tab.FAVORITES) {
            "No favorites yet. Mark music as a favorite in Jellyfin and it shows up here."
        } else {
            "No ${tab.label.lowercase()} on this server."
        }
        PagedColumn(state, empty, right, library::openMenu) { index, item ->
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
private fun LetterBar(total: Int?, onJump: (Char) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        letters.forEach { letter ->
            Surface(
                onClick = { onJump(letter) },
                modifier = Modifier.weight(1f).height(26.dp),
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
            fontSize = 13.sp,
        )
    }
}
