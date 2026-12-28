package app.harmonious.tv.data

import android.content.Context
import app.harmonious.tv.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.exception.SecureConnectionException
import org.jellyfin.sdk.api.client.extensions.authenticateUserByName
import org.jellyfin.sdk.api.client.extensions.authenticateWithQuickConnect
import org.jellyfin.sdk.api.client.extensions.authenticationApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.api.AuthenticationResult

data class Server(val url: String, val name: String, val quickConnect: Boolean)

/** A problem with a message that can be shown on screen as it is. */
class SignInError(message: String) : Exception(message)

/** Every call runs off the main thread: the SDK may read a response body on the caller's thread. */
class JellyfinClient(context: Context) {
    private val jellyfin = createJellyfin {
        this.context = context.applicationContext
        clientInfo = ClientInfo(name = "Harmonious", version = BuildConfig.VERSION_NAME)
    }

    /** Finds a supported Jellyfin server at whatever was typed. */
    suspend fun connect(input: String): Server = withContext(Dispatchers.IO) {
        val candidates = serverAddressCandidates(input)
        if (candidates.isEmpty()) throw SignInError("That doesn't look like a server address.")

        var certificateProblem = false
        for (url in candidates) {
            val api = jellyfin.createApi(baseUrl = url)
            val info = try {
                api.systemApi.getPublicSystemInfo().content
            } catch (e: SecureConnectionException) {
                certificateProblem = true
                continue
            } catch (e: ApiClientException) {
                continue
            }
            if (info.productName?.contains("Jellyfin", ignoreCase = true) != true) continue
            if (!isSupportedServerVersion(info.version)) {
                throw SignInError(
                    "That server runs Jellyfin ${info.version ?: "(unknown version)"}. " +
                        "Harmonious needs $MINIMUM_SERVER_VERSION or newer.",
                )
            }
            val quickConnect = optional { api.authenticationApi.getQuickConnectEnabled().content } ?: false
            return@withContext Server(url, info.serverName ?: url, quickConnect)
        }
        throw SignInError(
            if (certificateProblem) "The server's security certificate isn't trusted by this TV."
            else "No Jellyfin server answered there. Check the address and that the TV is on the network.",
        )
    }

    suspend fun signIn(server: Server, userName: String, password: String): Session = withContext(Dispatchers.IO) {
        val api = jellyfin.createApi(baseUrl = server.url)
        try {
            session(server, api.authenticationApi.authenticateUserByName(userName, password).content)
        } catch (e: InvalidStatusException) {
            throw SignInError(if (e.status == 401) "Wrong username or password." else "The server refused (${e.status}).")
        } catch (e: ApiClientException) {
            throw SignInError("Couldn't reach the server.")
        }
    }

    /** Shows a code through [onCode], then waits for it to be approved on another device. */
    suspend fun quickConnect(server: Server, onCode: (String) -> Unit): Session = withContext(Dispatchers.IO) {
        val api = jellyfin.createApi(baseUrl = server.url)
        try {
            val request = api.authenticationApi.initiateQuickConnect().content
            withContext(Dispatchers.Main) { onCode(request.code) }
            while (true) {
                delay(3_000)
                if (api.authenticationApi.getQuickConnectState(request.secret).content.authenticated) break
            }
            session(server, api.authenticationApi.authenticateWithQuickConnect(request.secret).content)
        } catch (e: ApiClientException) {
            throw SignInError("Quick Connect stopped. Try again for a new code.")
        }
    }

    /** False only when the server says the token is no longer valid. */
    suspend fun isStillSignedIn(session: Session): Boolean = withContext(Dispatchers.IO) {
        try {
            api(session).userApi.getCurrentUser()
            true
        } catch (e: InvalidStatusException) {
            e.status != 401
        } catch (e: ApiClientException) {
            true
        }
    }

    /** Tells the server to drop the token. Signing out locally works even if this fails. */
    suspend fun signOut(session: Session): Unit = withContext(Dispatchers.IO) {
        optional { api(session).sessionApi.reportSessionEnded() }
    }

    private fun api(session: Session): ApiClient =
        jellyfin.createApi(baseUrl = session.serverUrl, accessToken = session.accessToken)

    private fun session(server: Server, result: AuthenticationResult): Session {
        val token = result.accessToken ?: throw SignInError("The server didn't return a session.")
        return Session(server.url, server.name, result.user?.name.orEmpty(), token)
    }

    private inline fun <T> optional(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiClientException) {
        null
    }
}
