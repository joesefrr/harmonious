package app.harmonious.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Text
import app.harmonious.tv.BuildConfig
import app.harmonious.tv.data.Session
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.NavButton
import app.harmonious.tv.ui.components.Panel
import app.harmonious.tv.ui.components.TextSize

@Composable
fun ColumnScope.Settings(
    glass: Glass,
    library: LibraryViewModel,
    player: PlayerViewModel,
    session: Session,
    onSignOut: () -> Unit,
    onGlassTest: () -> Unit,
) {
    val first = remember { FocusRequester() }
    // Coming back from the player, focus returns to the button that opened it instead.
    val returning = remember { library.refocus != null }
    LaunchedEffect(Unit) { if (!returning) first.requestFocus() }

    var confirming by remember { mutableStateOf(false) }
    if (confirming) SignOutDialog(session.serverName, onSignOut) { confirming = false }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Settings", Modifier.weight(1f), color = Color.White, fontSize = TextSize.title)
        QuickActions(library, player)
    }
    glass.Panel(Modifier.weight(1f).fillMaxWidth(), padding = 24.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Signed in to ${session.serverName} as ${session.userName}",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = TextSize.body,
            )
            val width = Modifier.width(240.dp)
            NavButton("Reload library", { library.open(session, again = true) }, width.focusRequester(first))
            if (BuildConfig.DEBUG) NavButton("Glass test", onGlassTest, width)
            NavButton("Sign out", { confirming = true }, width)
            Text(
                "Harmonious ${BuildConfig.VERSION_NAME}",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = TextSize.caption,
            )
        }
    }
}

/** Asks first, as signing in again with a remote is slow. Cancel has focus. */
@Composable
private fun SignOutDialog(server: String, onSignOut: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        val cancel = remember { FocusRequester() }
        LaunchedEffect(Unit) { cancel.requestFocus() }
        Column(Modifier.menuCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Sign out of $server?", color = Color.White, fontSize = TextSize.heading)
            NavButton("Cancel", onDismiss, Modifier.fillMaxWidth().focusRequester(cancel))
            NavButton("Sign out", onSignOut, Modifier.fillMaxWidth())
        }
    }
}
