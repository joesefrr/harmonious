package app.harmonious.tv.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Button
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import app.harmonious.tv.data.Session
import app.harmonious.tv.glass.GlassPanel
import app.harmonious.tv.glass.GlassTier
import app.harmonious.tv.glass.backdropSource
import app.harmonious.tv.glass.rememberBackdrop
import app.harmonious.tv.ui.SampleAlbum

/** A plain album list and player, standing in until library browsing (M3) and now playing (M4). */
@Composable
fun LibraryScreen(
    background: SampleAlbum,
    session: Session,
    player: PlayerViewModel,
    onSignOut: () -> Unit,
    onGlassTest: () -> Unit,
    library: LibraryViewModel = viewModel(),
) {
    val backdrop = rememberBackdrop()
    val tier = remember { GlassTier.best(android.os.Build.VERSION.SDK_INT) }
    val albums = library.albums
    val first = remember { FocusRequester() }

    LaunchedEffect(background) {
        backdrop.blurredArt = background.blurred
        backdrop.brightness = background.brightness
    }
    LaunchedEffect(session) { library.load(session) }
    LaunchedEffect(albums) { if (!albums.isNullOrEmpty()) first.requestFocus() }

    Box(Modifier.fillMaxSize()) {
        Image(
            bitmap = background.art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().onSizeChanged { backdrop.size = it }.backdropSource(backdrop),
        )
        Column(
            Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Albums", color = Color.White, fontSize = 28.sp, modifier = Modifier.weight(1f))
                Button(onClick = { library.load(session, again = true) }) { Text("Reload") }
                Button(onClick = onGlassTest) { Text("Glass test") }
                Button(onClick = onSignOut) { Text("Sign out") }
            }

            GlassPanel(backdrop, tier, Modifier.weight(1f).fillMaxWidth(), contentPadding = 12.dp) {
                when {
                    albums == null -> Text(library.error ?: "Loading albums…", color = Color.White)
                    albums.isEmpty() -> Text("No albums on this server.", color = Color.White)
                    else -> LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(albums, key = { _, album -> album.id }) { index, album ->
                            ListItem(
                                selected = false,
                                colors = ListItemDefaults.colors(
                                    contentColor = Color.White,
                                    focusedContainerColor = Color.White,
                                    focusedContentColor = Color.Black,
                                ),
                                scale = ListItemDefaults.scale(focusedScale = 1.02f),
                                onClick = { library.open(session, album, player::play) },
                                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                                headlineContent = { Text(album.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(album.artist, maxLines = 1) },
                            )
                        }
                    }
                }
            }

            val message = player.error ?: library.error.takeIf { albums != null }
            if (message != null) Text(message, color = Color(0xFFFFB4AB), fontSize = 15.sp)

            PlayerBar(player) { content -> GlassPanel(backdrop, tier, Modifier.fillMaxWidth(), contentPadding = 14.dp) { content() } }
        }
    }
}

@Composable
private fun PlayerBar(player: PlayerViewModel, panel: @Composable (@Composable () -> Unit) -> Unit) {
    val playing = player.nowPlaying ?: return
    panel {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(playing.title, color = Color.White, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${playing.artist} · track ${playing.track} of ${playing.trackCount} · " +
                        if (playing.buffering) "loading…" else "${time(playing.positionMs)} / ${time(playing.durationMs)}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    maxLines = 1,
                )
            }
            Button(onClick = player::previous) { Text("Previous") }
            Button(onClick = player::togglePlay) { Text(if (playing.playing) "Pause" else "Play") }
            Button(onClick = player::next) { Text("Next") }
        }
    }
}

private fun time(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1_000 % 60)
