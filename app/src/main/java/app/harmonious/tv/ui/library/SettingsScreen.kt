package app.harmonious.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.harmonious.tv.data.Session
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.NavButton
import app.harmonious.tv.ui.components.Panel

@Composable
fun ColumnScope.Settings(
    glass: Glass,
    library: LibraryViewModel,
    session: Session,
    onSignOut: () -> Unit,
    onGlassTest: () -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }

    Text("Settings", color = Color.White, fontSize = 26.sp)
    glass.Panel(Modifier.weight(1f).fillMaxWidth(), padding = 24.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Signed in to ${session.serverName} as ${session.userName}",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 15.sp,
            )
            val width = Modifier.width(240.dp)
            NavButton("Reload library", { library.open(session, again = true) }, width.focusRequester(first))
            NavButton("Glass test", onGlassTest, width)
            NavButton("Sign out", onSignOut, width)
        }
    }
}
