package app.harmonious.tv.ui.auth

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.harmonious.tv.data.JellyfinClient
import app.harmonious.tv.data.Server
import app.harmonious.tv.data.Session
import app.harmonious.tv.data.SessionStore
import app.harmonious.tv.data.SignInError
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface AuthState {
    data object ServerEntry : AuthState
    data class SignIn(val server: Server) : AuthState
    data class SignedIn(val session: Session) : AuthState
}

class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val client = JellyfinClient(application)
    private val store = SessionStore(application)

    var state by mutableStateOf<AuthState>(AuthState.ServerEntry)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var quickConnectCode by mutableStateOf<String?>(null)
        private set

    private var work: Job? = null
    private var quickConnectJob: Job? = null

    init {
        store.load()?.let { session ->
            state = AuthState.SignedIn(session)
            work = viewModelScope.launch {
                if (!client.isStillSignedIn(session)) {
                    forget()
                    error = "Your sign-in expired. Connect again."
                }
            }
        }
    }

    fun connect(address: String) = run {
        state = AuthState.SignIn(client.connect(address))
    }

    fun signIn(userName: String, password: String) {
        val server = (state as? AuthState.SignIn)?.server ?: return
        stopQuickConnect()
        run { complete(client.signIn(server, userName, password)) }
    }

    fun startQuickConnect() {
        val server = (state as? AuthState.SignIn)?.server ?: return
        stopQuickConnect()
        error = null
        quickConnectJob = viewModelScope.launch {
            try {
                complete(client.quickConnect(server) { quickConnectCode = it })
            } catch (e: SignInError) {
                error = e.message
            }
            quickConnectCode = null
        }
    }

    fun changeServer() {
        stopQuickConnect()
        work?.cancel()
        busy = false
        error = null
        state = AuthState.ServerEntry
    }

    fun signOut() {
        val session = (state as? AuthState.SignedIn)?.session ?: return
        work?.cancel()
        forget()
        viewModelScope.launch { client.signOut(session) }
    }

    private fun complete(session: Session) {
        store.save(session)
        error = null
        state = AuthState.SignedIn(session)
    }

    private fun forget() {
        store.clear()
        state = AuthState.ServerEntry
    }

    private fun stopQuickConnect() {
        quickConnectJob?.cancel()
        quickConnectCode = null
    }

    private fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        work = viewModelScope.launch {
            try {
                block()
            } catch (e: SignInError) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }
}
