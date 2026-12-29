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
import org.jellyfin.sdk.api.client.extensions.artistApi
import org.jellyfin.sdk.api.client.extensions.audioApi
import org.jellyfin.sdk.api.client.extensions.authenticationApi
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.instantMixApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.lyricApi
import org.jellyfin.sdk.api.client.extensions.userDataApi
import org.jellyfin.sdk.api.client.extensions.playlistApi
import org.jellyfin.sdk.api.client.util.AuthorizationHeaderBuilder
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.api.AuthenticationResult
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemDtoQueryResult
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.api.SortOrder
import java.util.UUID

data class Server(val url: String, val name: String, val quickConnect: Boolean)

/** Where playback of one song has got to, as the server is told it. */
data class PlaybackState(val songId: String, val positionMs: Long, val paused: Boolean, val transcoded: Boolean)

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

    /** Tells the server a song has started, so that it shows as now playing and counts as played. */
    suspend fun reportStart(session: Session, state: PlaybackState): Unit = withContext(Dispatchers.IO) {
        optional {
            api(session).sessionApi.reportPlaybackStart(
                PlaybackStartInfo(
                    itemId = UUID.fromString(state.songId),
                    positionTicks = state.positionMs * TICKS_PER_MS,
                    isPaused = state.paused,
                    isMuted = false,
                    canSeek = true,
                    playMethod = state.playMethod(),
                    repeatMode = RepeatMode.REPEAT_NONE,
                    playbackOrder = PlaybackOrder.DEFAULT,
                ),
            )
        }
    }

    suspend fun reportProgress(session: Session, state: PlaybackState): Unit = withContext(Dispatchers.IO) {
        optional {
            api(session).sessionApi.reportPlaybackProgress(
                PlaybackProgressInfo(
                    itemId = UUID.fromString(state.songId),
                    positionTicks = state.positionMs * TICKS_PER_MS,
                    isPaused = state.paused,
                    isMuted = false,
                    canSeek = true,
                    playMethod = state.playMethod(),
                    repeatMode = RepeatMode.REPEAT_NONE,
                    playbackOrder = PlaybackOrder.DEFAULT,
                ),
            )
        }
    }

    suspend fun reportStopped(session: Session, state: PlaybackState): Unit = withContext(Dispatchers.IO) {
        optional {
            api(session).sessionApi.reportPlaybackStopped(
                PlaybackStopInfo(
                    itemId = UUID.fromString(state.songId),
                    positionTicks = state.positionMs * TICKS_PER_MS,
                    failed = false,
                ),
            )
        }
    }

    private fun PlaybackState.playMethod() = if (transcoded) PlayMethod.TRANSCODE else PlayMethod.DIRECT_PLAY

    /** [limit] items of [query] starting at [start], and how many there are altogether. */
    suspend fun page(session: Session, query: Query, start: Int, limit: Int): Page = withContext(Dispatchers.IO) {
        val api = api(session)
        if (query == Query.Favorites) return@withContext favorites(api, start, limit)
        val result = when (query) {
            Query.Albums -> items(api, BaseItemKind.MUSIC_ALBUM, start, limit)
            Query.Songs -> items(api, BaseItemKind.AUDIO, start, limit, sortBy = listOf(ItemSortBy.NAME))
            Query.Playlists -> items(api, BaseItemKind.PLAYLIST, start, limit)
            Query.Artists -> api.artistApi.getAlbumArtists(
                startIndex = start,
                limit = limit,
                sortBy = listOf(ItemSortBy.SORT_NAME),
                enableTotalRecordCount = true,
            ).content
            is Query.ArtistAlbums -> api.libraryApi.getItems(
                albumArtistIds = listOf(UUID.fromString(query.artistId)),
                includeItemTypes = listOf(BaseItemKind.MUSIC_ALBUM),
                recursive = true,
                sortBy = listOf(ItemSortBy.PRODUCTION_YEAR, ItemSortBy.SORT_NAME),
                startIndex = start,
                limit = limit,
            ).content
            is Query.AlbumTracks -> api.libraryApi.getItems(
                parentId = UUID.fromString(query.albumId),
                includeItemTypes = listOf(BaseItemKind.AUDIO),
                recursive = true,
                sortBy = listOf(ItemSortBy.PARENT_INDEX_NUMBER, ItemSortBy.INDEX_NUMBER, ItemSortBy.SORT_NAME),
                fields = listOf(ItemFields.MEDIA_SOURCES),
                startIndex = start,
                limit = limit,
            ).content
            is Query.PlaylistTracks -> api.playlistApi.getPlaylistItems(
                playlistId = UUID.fromString(query.playlistId),
                fields = listOf(ItemFields.MEDIA_SOURCES),
                startIndex = start,
                limit = limit,
            ).content
            Query.Favorites -> error("Handled above")
            is Query.RandomSongs -> items(
                api, BaseItemKind.AUDIO, start, limit,
                sortBy = listOf(ItemSortBy.RANDOM),
                favoritesOnly = query.favoritesOnly,
            )
            Query.MostPlayed -> items(
                api, BaseItemKind.AUDIO, start, limit,
                sortBy = listOf(ItemSortBy.PLAY_COUNT, ItemSortBy.SORT_NAME),
                sortOrder = listOf(SortOrder.DESCENDING, SortOrder.ASCENDING),
                filters = listOf(ItemFilter.IS_PLAYED),
            )
            Query.Explore -> items(api, BaseItemKind.MUSIC_ALBUM, start, limit, sortBy = listOf(ItemSortBy.RANDOM))
            // By year first, as not every album has a full release date.
            Query.NewReleases -> items(
                api, BaseItemKind.MUSIC_ALBUM, start, limit,
                sortBy = listOf(ItemSortBy.PRODUCTION_YEAR, ItemSortBy.PREMIERE_DATE, ItemSortBy.SORT_NAME),
                sortOrder = listOf(SortOrder.DESCENDING, SortOrder.DESCENDING, SortOrder.ASCENDING),
            )
            is Query.Search -> when (query.kind) {
                Kind.ARTIST -> api.artistApi.getAlbumArtists(searchTerm = query.term, limit = limit).content
                Kind.ALBUM -> items(api, BaseItemKind.MUSIC_ALBUM, start, limit, term = query.term)
                Kind.SONG -> items(api, BaseItemKind.AUDIO, start, limit, term = query.term)
                Kind.PLAYLIST -> items(api, BaseItemKind.PLAYLIST, start, limit, term = query.term)
            }
        }
        val hasAlac = hasDecoder("audio/alac")
        // The home screen shows covers much larger than a list row does.
        val onHome = query == Query.MostPlayed || query == Query.Explore || query == Query.NewReleases
        val artWidth = if (onHome) CARD_ART else ROW_ART
        Page(result.items.map { item(api, it, hasAlac, artWidth) }, result.totalRecordCount)
    }

    /** Up to [limit] songs like [songId], as the server's Instant Mix picks them. It may include that song. */
    suspend fun similarSongs(session: Session, songId: String, limit: Int): List<Track> = withContext(Dispatchers.IO) {
        val api = api(session)
        val found = api.instantMixApi.getInstantMixFromSong(
            itemId = UUID.fromString(songId),
            limit = limit,
            fields = listOf(ItemFields.MEDIA_SOURCES),
        ).content.items
        val hasAlac = hasDecoder("audio/alac")
        found.filter { it.type == BaseItemKind.AUDIO }.mapNotNull { item(api, it, hasAlac).track }
    }

    /** A random favorite song, or any song if none is a favorite; null if there are no songs. */
    suspend fun featured(session: Session): Featured? = withContext(Dispatchers.IO) {
        val api = api(session)
        suspend fun random(favoritesOnly: Boolean) = items(
            api, BaseItemKind.AUDIO, 0, 1,
            sortBy = listOf(ItemSortBy.RANDOM),
            favoritesOnly = favoritesOnly,
        ).items.firstOrNull()

        val favorite = random(favoritesOnly = true)
        val dto = favorite ?: random(favoritesOnly = false) ?: return@withContext null
        val song = item(api, dto, hasDecoder("audio/alac"), CARD_ART)
        val album = dto.albumId?.let { albumId ->
            LibraryItem(
                id = albumId.toString(),
                kind = Kind.ALBUM,
                title = dto.album.orEmpty(),
                subtitle = dto.albumArtist.orEmpty(),
                artUrl = song.artUrl,
            )
        }
        Featured(song, album, favorite != null)
    }

    /** Favorite artists, then albums, playlists and songs; at most [limit] of each kind. */
    private suspend fun favorites(api: ApiClient, start: Int, limit: Int): Page {
        // Everything comes with the first page.
        if (start > 0) return Page(emptyList(), start)
        val artists = api.artistApi.getAlbumArtists(
            isFavorite = true,
            limit = limit,
            sortBy = listOf(ItemSortBy.SORT_NAME),
        ).content.items
        val others = listOf(BaseItemKind.MUSIC_ALBUM, BaseItemKind.PLAYLIST, BaseItemKind.AUDIO)
            .flatMap { items(api, it, 0, limit, favoritesOnly = true).items }
        val hasAlac = hasDecoder("audio/alac")
        val found = (artists + others).map { item(api, it, hasAlac) }.map {
            // Albums and songs can share a name, so say which is which.
            when (it.kind) {
                Kind.ALBUM -> it.copy(subtitle = "Album · ${it.subtitle}")
                Kind.SONG -> it.copy(subtitle = "Song · ${it.subtitle}")
                else -> it
            }
        }
        return Page(found, found.size)
    }

    suspend fun isFavorite(session: Session, itemId: String): Boolean = withContext(Dispatchers.IO) {
        api(session).libraryApi.getItem(UUID.fromString(itemId)).content.userData?.isFavorite == true
    }

    suspend fun setFavorite(session: Session, itemId: String, favorite: Boolean): Unit = withContext(Dispatchers.IO) {
        val userData = api(session).userDataApi
        val id = UUID.fromString(itemId)
        if (favorite) userData.markFavoriteItem(id) else userData.unmarkFavoriteItem(id)
    }

    /** The words of a song; null if the server has none. */
    suspend fun lyrics(session: Session, songId: String): Lyrics? = withContext(Dispatchers.IO) {
        val found = try {
            api(session).lyricApi.getLyrics(UUID.fromString(songId)).content
        } catch (e: InvalidStatusException) {
            if (e.status == 404) return@withContext null
            throw e
        }
        val lines = found.lyrics.map { LyricLine(it.text.trim(), it.start?.div(TICKS_PER_MS)) }
        if (lines.all { it.text.isEmpty() }) null else Lyrics(lines)
    }

    /** Where in the list of [query] the names starting with [letter] begin. */
    suspend fun indexOfLetter(session: Session, query: Query, letter: Char, total: Int): Int {
        if (letter == '#') return 0
        // Songs are listed by name, but the server's name filters go by sort name, which for a song
        // starts with its track number. So search the list itself.
        if (query == Query.Songs) {
            return firstIndexAtOrAfter(letter, total) { page(session, query, it, 1).items.firstOrNull()?.title.orEmpty() }
        }
        return withContext(Dispatchers.IO) {
            val api = api(session)
            val before = letter.toString()
            when (query) {
                Query.Artists -> api.artistApi.getAlbumArtists(
                    nameLessThan = before,
                    limit = 1,
                    enableTotalRecordCount = true,
                ).content.totalRecordCount
                else -> api.libraryApi.getItems(
                    includeItemTypes = listOf(BaseItemKind.MUSIC_ALBUM),
                    recursive = true,
                    nameLessThan = before,
                    limit = 1,
                    enableTotalRecordCount = true,
                ).content.totalRecordCount
            }
        }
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

    private suspend fun items(
        api: ApiClient,
        type: BaseItemKind,
        start: Int,
        limit: Int,
        sortBy: List<ItemSortBy> = listOf(ItemSortBy.SORT_NAME),
        term: String? = null,
        favoritesOnly: Boolean = false,
        sortOrder: List<SortOrder>? = null,
        filters: List<ItemFilter>? = null,
    ): BaseItemDtoQueryResult = api.libraryApi.getItems(
        includeItemTypes = listOf(type),
        recursive = true,
        sortBy = sortBy,
        sortOrder = sortOrder,
        filters = filters,
        searchTerm = term,
        isFavorite = if (favoritesOnly) true else null,
        fields = if (type == BaseItemKind.AUDIO) listOf(ItemFields.MEDIA_SOURCES) else null,
        startIndex = start,
        limit = limit,
        enableTotalRecordCount = true,
    ).content

    private fun item(api: ApiClient, item: BaseItemDto, hasAlac: Boolean, artWidth: Int = ROW_ART): LibraryItem {
        val kind = when (item.type) {
            BaseItemKind.MUSIC_ALBUM -> Kind.ALBUM
            BaseItemKind.MUSIC_ARTIST -> Kind.ARTIST
            BaseItemKind.PLAYLIST -> Kind.PLAYLIST
            else -> Kind.SONG
        }
        val artists = item.artists?.joinToString().orEmpty().ifEmpty { item.albumArtist.orEmpty() }
        // A song has no picture of its own; it borrows its album's.
        val artId = when {
            item.imageTags?.containsKey(ImageType.PRIMARY) == true -> item.id
            item.albumPrimaryImageTag != null -> item.albumId
            else -> null
        }
        return LibraryItem(
            id = item.id.toString(),
            kind = kind,
            title = item.name.orEmpty(),
            subtitle = when (kind) {
                Kind.ALBUM -> listOfNotNull(item.albumArtist, item.productionYear?.toString()).joinToString(" · ")
                Kind.SONG -> listOfNotNull(artists, item.album).filter { it.isNotEmpty() }.joinToString(" · ")
                Kind.ARTIST -> "Artist"
                Kind.PLAYLIST -> "Playlist"
            },
            artUrl = artId?.let { api.imageApi.getItemImageUrl(it, ImageType.PRIMARY, maxWidth = artWidth) },
            track = if (kind == Kind.SONG) track(api, item, artists, hasAlac) else null,
        )
    }

    private fun track(api: ApiClient, item: BaseItemDto, artists: String, hasAlac: Boolean): Track {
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
            artist = artists,
            album = item.album.orEmpty(),
            artUrl = api.imageApi.getItemImageUrl(item.albumId ?: item.id, ImageType.PRIMARY, maxWidth = 640),
            streamUrl = withoutApiKey(url),
            transcoded = !direct,
            albumId = item.albumId?.toString(),
            trackGainDb = item.normalizationGain,
            albumGainDb = item.albumNormalizationGain,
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

    private companion object {
        /** The server counts time in ticks of 100 nanoseconds. */
        const val TICKS_PER_MS = 10_000L
        const val ROW_ART = 160
        const val CARD_ART = 320
    }

    private inline fun <T> optional(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiClientException) {
        null
    }
}
