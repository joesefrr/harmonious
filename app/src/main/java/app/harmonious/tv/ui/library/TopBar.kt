package app.harmonious.tv.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text

/** A button that stays filled while it names where the user is, even with focus elsewhere. */
@Composable
fun NavButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, current: Boolean = false) {
    Button(
        onClick = onClick,
        modifier = modifier,
        // The default focused colour is dark, which doesn't stand out over the art. The ring tells
        // the focused button apart from the filled one that names the screen.
        colors = ButtonDefaults.colors(
            containerColor = if (current) Color.White else Color.White.copy(alpha = 0.18f),
            contentColor = if (current) Color.Black else Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        border = ButtonDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White), inset = 4.dp, shape = CircleShape),
        ),
    ) { Text(label) }
}

/** Home, Library, Search and Settings, at the top of the home and library screens. */
@Composable
fun TopBar(library: LibraryViewModel, modifier: Modifier = Modifier, takeFocus: Boolean = false) {
    val atHome = library.screens.last() == Screen.Home
    val current = remember { FocusRequester() }
    LaunchedEffect(takeFocus) { if (takeFocus) current.requestFocus() }

    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NavButton(
            "Home",
            library::showHome,
            if (atHome) Modifier.focusRequester(current) else Modifier,
            current = atHome,
        )
        NavButton(
            "Library",
            library::showLibrary,
            if (atHome) Modifier else Modifier.focusRequester(current),
            current = !atHome,
        )
        NavButton("Search", library::showSearch)
        Spacer(Modifier.weight(1f))
        NavButton("Settings", library::showSettings)
    }
}
