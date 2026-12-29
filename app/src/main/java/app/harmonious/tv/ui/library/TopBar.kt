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
import app.harmonious.tv.ui.components.NavButton

/** Home, Library, Search, the quick actions and Settings, at the top of the home and library screens. */
@Composable
fun TopBar(library: LibraryViewModel, player: PlayerViewModel, modifier: Modifier = Modifier, takeFocus: Boolean = false) {
    val atHome = library.screens.last() == Screen.Home
    val current = remember { FocusRequester() }
    LaunchedEffect(takeFocus) { if (takeFocus) current.requestFocus() }

    val search = remember { FocusRequester() }
    val settings = remember { FocusRequester() }
    LaunchedEffect(library.refocus) {
        val target = when (library.refocus) {
            Opener.SEARCH -> search
            Opener.SETTINGS -> settings
            else -> return@LaunchedEffect
        }
        target.requestFocus()
        library.refocus = null
    }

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
        NavButton("Search", library::showSearch, Modifier.focusRequester(search))
        Spacer(Modifier.weight(1f))
        QuickActions(library, player)
        NavButton("Settings", library::showSettings, Modifier.focusRequester(settings))
    }
}
