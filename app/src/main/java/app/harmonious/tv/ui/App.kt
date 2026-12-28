package app.harmonious.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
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
import app.harmonious.tv.ui.auth.SignedInScreen

@Composable
fun App(auth: AuthViewModel = viewModel()) {
    var glassTest by rememberSaveable { mutableStateOf(false) }
    val background = remember { sampleAlbums()[3] }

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
            SignedInScreen(background, state.session, auth::signOut, onGlassTest = { glassTest = true })
    }
}
