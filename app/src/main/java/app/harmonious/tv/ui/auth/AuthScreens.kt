package app.harmonious.tv.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import app.harmonious.tv.data.Server
import app.harmonious.tv.data.Session
import app.harmonious.tv.glass.Backdrop
import app.harmonious.tv.glass.GlassPanel
import app.harmonious.tv.glass.GlassTier
import app.harmonious.tv.glass.backdropSource
import app.harmonious.tv.glass.rememberBackdrop
import app.harmonious.tv.ui.SampleAlbum

/** A centred glass card over background art, shared by the signed-out and signed-in screens. */
@Composable
private fun GlassCard(background: SampleAlbum, content: @Composable ColumnScope.() -> Unit) {
    val backdrop: Backdrop = rememberBackdrop()
    val tier = remember { GlassTier.best(android.os.Build.VERSION.SDK_INT) }
    LaunchedEffect(background) {
        backdrop.blurredArt = background.blurred
        backdrop.brightness = background.brightness
    }

    Box(Modifier.fillMaxSize()) {
        Image(
            bitmap = background.art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().onSizeChanged { backdrop.size = it }.backdropSource(backdrop),
        )
        // The card scrolls above the on-screen keyboard, keeping the focused box in view.
        Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.Center) {
            GlassPanel(backdrop, tier, Modifier.padding(vertical = 16.dp), contentPadding = 24.dp) {
                Column(
                    Modifier.width(420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, color = Color.White, fontSize = 30.sp)

@Composable
private fun Note(text: String, color: Color = Color.White.copy(alpha = 0.85f)) =
    Text(text, color = color, fontSize = 15.sp)

@Composable
private fun ErrorNote(error: String?) {
    if (error != null) Note(error, Color(0xFFFFB4AB))
}

@Composable
fun ServerScreen(
    background: SampleAlbum,
    busy: Boolean,
    error: String?,
    onConnect: (String) -> Unit,
    onGlassTest: () -> Unit,
) {
    var address by rememberSaveable { mutableStateOf("") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }

    GlassCard(background) {
        Title("Connect to Jellyfin")
        Note("Enter your server's address, for example 192.168.1.20 or music.example.com")
        TvTextField(
            value = address,
            onValueChange = { address = it },
            placeholder = "Server address",
            modifier = Modifier.focusRequester(first),
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
            onDone = { onConnect(address) },
        )
        ErrorNote(error)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onConnect(address) }) { Text(if (busy) "Connecting…" else "Connect") }
            Button(onClick = onGlassTest) { Text("Glass test") }
        }
    }
}

@Composable
fun SignInScreen(
    background: SampleAlbum,
    server: Server,
    busy: Boolean,
    error: String?,
    quickConnectCode: String?,
    onSignIn: (String, String) -> Unit,
    onQuickConnect: () -> Unit,
    onChangeServer: () -> Unit,
) {
    var userName by rememberSaveable { mutableStateOf("") }
    // Deliberately not saveable: the password is never written anywhere.
    var password by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (server.quickConnect) onQuickConnect()
        first.requestFocus()
    }

    GlassCard(background) {
        Title("Sign in to ${server.name}")
        if (server.url.startsWith("http://")) {
            Note("This connection isn't encrypted. Use it only on a network you trust.", Color(0xFFFFE08A))
        }
        if (quickConnectCode != null) {
            Note("Quick Connect: enter this code in Jellyfin on your phone or computer.")
            Text(quickConnectCode, color = Color.White, fontSize = 40.sp, letterSpacing = 8.sp)
            Note("Or sign in with your password:")
        }
        TvTextField(userName, { userName = it }, "Username", Modifier.focusRequester(first))
        TvTextField(
            value = password,
            onValueChange = { password = it },
            placeholder = "Password",
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            onDone = { onSignIn(userName, password) },
        )
        ErrorNote(error)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onSignIn(userName, password) }) { Text(if (busy) "Signing in…" else "Sign in") }
            if (server.quickConnect && quickConnectCode == null) {
                Button(onClick = onQuickConnect) { Text("New code") }
            }
            Button(onClick = onChangeServer) { Text("Change server") }
        }
    }
}

/** Placeholder home until library browsing arrives. */
@Composable
fun SignedInScreen(background: SampleAlbum, session: Session, onSignOut: () -> Unit, onGlassTest: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }

    GlassCard(background) {
        Title("Signed in as ${session.userName}")
        Note("${session.serverName} · ${session.serverUrl}")
        Note("Your library will appear here in a later version.")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onGlassTest, modifier = Modifier.focusRequester(first)) { Text("Glass test") }
            Button(onClick = onSignOut) { Text("Sign out") }
        }
    }
}
