package app.harmonious.tv.ui.library

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import app.harmonious.tv.data.LibraryItem
import app.harmonious.tv.data.Track

private val selectKeys = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

/** Opened by holding OK on a song, album or playlist. */
@Composable
fun QueueMenu(item: LibraryItem, library: LibraryViewModel, player: PlayerViewModel) {
    val close = { library.menuFor = null }
    val favorite = library.favorites[item.id]
    LaunchedEffect(item.id) { library.checkFavorite(item.id) }
    val add = { queue: (List<Track>) -> Unit ->
        close()
        library.tracksOf(item) { tracks ->
            if (tracks == null) player.say("Couldn't load those songs from the server.") else queue(tracks)
        }
    }

    Dialog(onDismissRequest = close) {
        val first = remember { FocusRequester() }
        // The default focused colour is dark, which would vanish into this card.
        val colors = ButtonDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.14f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        )
        // OK is still held down when this opens; letting go of it mustn't choose anything.
        var pressedHere by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { first.requestFocus() }

        Column(
            Modifier
                .menuCard()
                .onPreviewKeyEvent {
                    if (it.key.nativeKeyCode !in selectKeys) return@onPreviewKeyEvent false
                    if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) pressedHere = true
                    !pressedHere
                },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(item.title, color = Color.White, fontSize = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Button(
                onClick = { add(player::playNext) },
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                colors = colors,
            ) {
                Text("Play next")
            }
            Button(onClick = { add(player::addToQueue) }, modifier = Modifier.fillMaxWidth(), colors = colors) {
                Text("Add to queue")
            }
            Button(
                onClick = {
                    if (favorite == null) return@Button
                    close()
                    library.toggleFavorite(item.id) { player.say("Couldn't change that favorite on the server.") }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = colors,
            ) {
                Text(if (favorite == true) "Remove from favorites" else "Add to favorites")
            }
        }
    }
}

/** The card that menus and questions sit on. */
fun Modifier.menuCard() = width(320.dp).background(Color(0xF0202028), RoundedCornerShape(24.dp)).padding(24.dp)
