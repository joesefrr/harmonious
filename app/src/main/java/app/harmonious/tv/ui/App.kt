package app.harmonious.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import app.harmonious.tv.ui.auth.AuthState
import app.harmonious.tv.ui.auth.AuthViewModel
import app.harmonious.tv.ui.auth.ServerScreen
import app.harmonious.tv.ui.auth.SignInScreen
import app.harmonious.tv.ui.components.plainBackground
import app.harmonious.tv.ui.library.LibraryScreen
import app.harmonious.tv.ui.library.PlayerViewModel

@Composable
fun App(auth: AuthViewModel = viewModel(), player: PlayerViewModel = viewModel()) {
    var glassTest by rememberSaveable { mutableStateOf(false) }
    val background = remember { plainBackground() }

    // Nothing keeps playing once signed out, whether by choice or because the sign-in expired.
    val signedIn = auth.state is AuthState.SignedIn
    LaunchedEffect(signedIn) { if (!signedIn) player.stop() }

    if (glassTest) {
        BackHandler { glassTest = false }
        PrototypeScreen()
        return
    }

    when (val state = auth.state) {
        AuthState.ServerEntry ->
            ServerScreen(background, auth.busy, auth.error, auth::connect, onGlassTest = { glassTest = true })
        is AuthState.SignIn -> {
            BackHandler { auth.changeServer() }
            SignInScreen(
                background, state.server, auth.busy, auth.error, auth.quickConnectCode,
                onSignIn = auth::signIn,
                onQuickConnect = auth::startQuickConnect,
                onChangeServer = auth::changeServer,
            )
        }
        is AuthState.SignedIn ->
            LibraryScreen(
                background, state.session, player,
                onSignOut = {
                    player.stop()
                    auth.signOut()
                },
                onGlassTest = { glassTest = true },
            )
    }
}
