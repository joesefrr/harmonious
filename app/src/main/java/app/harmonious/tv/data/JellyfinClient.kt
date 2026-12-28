package app.harmonious.tv.data

import android.content.Context
import android.media.MediaCodecList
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
import org.jellyfin.sdk.api.client.extensions.audioApi
import org.jellyfin.sdk.api.client.extensions.authenticationApi
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.util.AuthorizationHeaderBuilder
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.api.AuthenticationResult
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.MediaStreamType
import java.util.UUID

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

    /** The first [limit] albums by name. The full library with paging comes with browsing (M3). */
    suspend fun albums(session: Session, limit: Int = 200): List<Album> = withContext(Dispatchers.IO) {
        api(session).libraryApi.getItems(
            includeItemTypes = listOf(BaseItemKind.MUSIC_ALBUM),
            recursive = true,
            sortBy = listOf(ItemSortBy.SORT_NAME),
            limit = limit,
        ).content.items.map { Album(it.id.toString(), it.name.orEmpty(), it.albumArtist.orEmpty()) }
    }

    /** An album's tracks in disc and track order, each with the URL to play it from. */
    suspend fun tracks(session: Session, album: Album): List<Track> = withContext(Dispatchers.IO) {
        val api = api(session)
        val hasAlac = hasDecoder("audio/alac")
        api.libraryApi.getItems(
            parentId = UUID.fromString(album.id),
            includeItemTypes = listOf(BaseItemKind.AUDIO),
            recursive = true,
            sortBy = listOf(ItemSortBy.PARENT_INDEX_NUMBER, ItemSortBy.INDEX_NUMBER, ItemSortBy.SORT_NAME),
            fields = listOf(ItemFields.MEDIA_SOURCES),
        ).content.items.map { track(api, it, album, hasAlac) }
    }

    /** The value of the Authorization header that media requests need. */
    fun authorizationHeader(session: Session): String = api(session).let {
        AuthorizationHeaderBuilder.buildHeader(
            it.clientInfo.name,
            it.clientInfo.version,
            it.deviceInfo.id,
            it.deviceInfo.name,
            session.accessToken,
        )
    }

    private fun track(api: ApiClient, item: BaseItemDto, album: Album, hasAlac: Boolean): Track {
        val source = item.mediaSources?.firstOrNull()
        val codec = source?.mediaStreams?.firstOrNull { it.type == MediaStreamType.AUDIO }?.codec
        val direct = canDirectPlay(source?.container, codec, hasAlac)
        val url = if (direct) {
            api.audioApi.getAudioStreamUrl(item.id, static = true)
        } else {
            api.audioApi.getUniversalAudioStreamUrl(
                item.id,
                // Nothing is offered for direct play, so the server always converts.
                container = emptyList(),
                deviceId = api.deviceInfo.id,
                audioCodec = "aac",
                maxStreamingBitrate = 320_000,
                audioBitRate = 320_000,
                transcodingContainer = "ts",
                transcodingProtocol = MediaStreamProtocol.HLS,
            )
        }
        return Track(
            id = item.id.toString(),
            title = item.name.orEmpty(),
            artist = item.artists?.joinToString().orEmpty().ifEmpty { album.artist },
            album = album.title,
            artUrl = api.imageApi.getItemImageUrl(UUID.fromString(album.id), ImageType.PRIMARY, maxWidth = 640),
            streamUrl = withoutApiKey(url),
            transcoded = !direct,
        )
    }

    private fun hasDecoder(mimeType: String): Boolean = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .any { codec -> !codec.isEncoder && codec.supportedTypes.any { it.equals(mimeType, ignoreCase = true) } }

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
