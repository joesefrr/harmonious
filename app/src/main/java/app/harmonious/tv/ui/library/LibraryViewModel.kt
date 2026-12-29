package app.harmonious.tv.ui.library

import android.app.Application
import android.content.Context
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.harmonious.tv.data.Featured
import app.harmonious.tv.data.JellyfinClient
import app.harmonious.tv.data.Kind
import app.harmonious.tv.data.LibraryItem
import app.harmonious.tv.data.Lyrics
import app.harmonious.tv.data.PagedList
import app.harmonious.tv.data.QUEUE_LIMIT
import app.harmonious.tv.data.Query
import app.harmonious.tv.data.Session
import app.harmonious.tv.data.VisualizerStyle
import app.harmonious.tv.data.Track
import app.harmonious.tv.data.shuffledFrom
import app.harmonious.tv.data.songsOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class Tab(val label: String, val query: Query) {
    ALBUMS("Albums", Query.Albums),
    ARTISTS("Artists", Query.Artists),
    SONGS("Songs", Query.Songs),
    PLAYLISTS("Playlists", Query.Playlists),
    FAVORITES("Favorites", Query.Favorites),
}

/** A list plus where the user was in it, so that going back returns to the same row. */
class ListState(val items: PagedList, val scroll: LazyListState = LazyListState()) {
    var focused by mutableIntStateOf(0)

    /** Set when the list should take focus, at [focused], the next time it is shown. */
    var takeFocus by mutableStateOf(false)
}

/** One of the home screen's rows of covers. */
enum class HomeRow(val title: String, val query: Query, val empty: String) {
    MOST_PLAYED(
        "Most played",
        Query.MostPlayed,
        "Nothing played yet. Songs played in other Jellyfin apps show up here.",
    ),
    EXPLORE("Explore from your library", Query.Explore, "No albums on this server."),
    NEW_RELEASES("Recently released albums", Query.NewReleases, "No albums on this server."),
}

/** Where focus was on the home screen: a button of the banner, or a row. */
sealed interface HomeSpot {
    data object Play : HomeSpot
    data object GoToAlbum : HomeSpot
    data class Row(val row: HomeRow) : HomeSpot
}

/** A button that leads away and takes focus again on the way back. */
enum class Opener { SEARCH, SETTINGS, TOP_OPEN, MINI_TITLE, MINI_OPEN, QUEUE }

sealed interface Screen {
    data object Home : Screen
    data object Library : Screen
    data object Settings : Screen
    data class Detail(val item: LibraryItem, val list: ListState) : Screen
    data object Search : Screen
    data object NowPlaying : Screen
    data object Queue : Screen
}

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val client = JellyfinClient(application)
    private var session: Session? = null

    var tab by mutableStateOf(Tab.ALBUMS)
        private set
    var tabs by mutableStateOf<Map<Tab, ListState>>(emptyMap())
        private set
    val screens = mutableStateListOf<Screen>(Screen.Home)

    var rows by mutableStateOf<Map<HomeRow, ListState>>(emptyMap())
        private set
    var featured by mutableStateOf<Featured?>(null)
        private set
    /** False until the server has said what the banner holds, if anything. */
    var featuredKnown by mutableStateOf(false)
        private set
    var homeScroll = ScrollState(0)
        private set
    /** The last row's height, kept so that the home screen can be scrolled the same way when it returns. */
    var homeLastRow by mutableIntStateOf(0)
    var homeSpot: HomeSpot = HomeSpot.Play
    /** Set when the home screen should take focus, at [homeSpot], the next time it is shown. */
    var homeTakeFocus by mutableStateOf(false)
    private var featuredJob: Job? = null

    /** Set after going back, until the button that was left takes focus again. */
    var refocus by mutableStateOf<Opener?>(null)
    private val openedBy = mutableMapOf<Screen, Opener>()

    var search by mutableStateOf("")
        private set
    /** Results by kind; null until something has been searched for. */
    var results by mutableStateOf<List<Pair<String, List<LibraryItem>>>?>(null)
        private set
    var searching by mutableStateOf(false)
        private set
    var searchFailed by mutableStateOf(false)
        private set
    val searchScroll = LazyListState()
    var searchFocus by mutableStateOf<String?>(null)

    /** What the "play next / add to queue" menu is open for. */
    var menuFor by mutableStateOf<LibraryItem?>(null)

    /** Which items are favorites, for those that have been asked about. */
    val favorites = mutableStateMapOf<String, Boolean>()

    /** Whether the now playing screen shows the words. */
    var showLyrics by mutableStateOf(false)

    // Apart from the session, so that signing out doesn't forget it.
    private val settings = application.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var visualizer by mutableStateOf(VisualizerStyle.named(settings.getString("visualizer", null)))
        private set

    fun nextVisualizer() {
        visualizer = visualizer.next()
        settings.edit().putString("visualizer", visualizer.name).apply()
    }

    private var searchJob: Job? = null
    private var jumpJob: Job? = null
    private var songsJob: Job? = null

    /** Starts over for a new sign-in, or to pick up changes on the server. */
    fun open(session: Session, again: Boolean = false) {
        if (session == this.session && !again) return
        this.session = session
        favorites.clear()
        menuFor = null
        tabs = Tab.entries.associateWith { tabList(session, it) }
        rows = HomeRow.entries.associateWith { list(session, it.query, HOME_ROW) }
        featured = null
        featuredKnown = false
        homeScroll = ScrollState(0)
        homeSpot = HomeSpot.Play
        homeTakeFocus = true
        pickFeatured()
        screens.clear()
        openedBy.clear()
        refocus = null
        screens.add(Screen.Home)
        type("")
    }

    fun select(chosen: Tab) {
        // Favorites get marked elsewhere, so look again each time the tab is opened.
        val session = session
        if (chosen == Tab.FAVORITES && session != null) tabs = tabs + (chosen to tabList(session, chosen))
        tab = chosen
    }

    /** Puts another random song in the banner. */
    private fun pickFeatured() {
        val session = session ?: return
        featuredJob?.cancel()
        featuredJob = viewModelScope.launch {
            try {
                featured = client.featured(session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Whatever was there stays; the rows below say if the server can't be reached.
            }
            featuredKnown = true
        }
    }

    fun showLibrary() {
        if (screens.last() == Screen.Library) return
        screens.add(Screen.Library)
        select(tab)
        tabs.getValue(tab).takeFocus = true
    }

    fun showHome() {
        while (back()) Unit
    }

    fun showSettings() {
        openedBy[Screen.Settings] = Opener.SETTINGS
        screens.add(Screen.Settings)
    }

    /** Asks the server, as favorites can be changed in other apps too. */
    fun checkFavorite(itemId: String) {
        val session = session ?: return
        viewModelScope.launch {
            try {
                favorites[itemId] = client.isFavorite(session, itemId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Left as it was; changing it will say if the server can't be reached.
            }
        }
    }

    /** Flips a favorite that [checkFavorite] has asked about, and calls [onFailed] if that didn't work. */
    fun toggleFavorite(itemId: String, onFailed: () -> Unit) {
        val session = session ?: return
        val favorite = !(favorites[itemId] ?: return)
        favorites[itemId] = favorite
        viewModelScope.launch {
            try {
                client.setFavorite(session, itemId, favorite)
                reloadFavorites(session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                favorites[itemId] = !favorite
                onFailed()
            }
        }
    }

    private suspend fun reloadFavorites(session: Session) {
        val fresh = tabList(session, Tab.FAVORITES).items
        // The old list stays up until the new one is here, or focus and the place in it would be lost.
        snapshotFlow { fresh.total != null || fresh.failed }.first { it }
        val old = tabs[Tab.FAVORITES] ?: return
        if (fresh.failed || session != this.session) return
        val state = ListState(fresh, old.scroll)
        state.focused = old.focused.coerceAtMost((fresh.total!! - 1).coerceAtLeast(0))
        state.takeFocus = tab == Tab.FAVORITES && screens.last() == Screen.Library
        tabs = tabs + (Tab.FAVORITES to state)
    }

    /** The words of a song, or null if it has none. Throws if the server can't be asked. */
    suspend fun lyrics(songId: String): Lyrics? = client.lyrics(checkNotNull(session), songId)

    private fun tabList(session: Session, tab: Tab) =
        list(session, tab.query, if (tab == Tab.FAVORITES) QUEUE_LIMIT else PAGE)

    fun show(item: LibraryItem) {
        val session = session ?: return
        val query = when (item.kind) {
            Kind.ALBUM -> Query.AlbumTracks(item.id)
            Kind.ARTIST -> Query.ArtistAlbums(item.id)
            Kind.PLAYLIST -> Query.PlaylistTracks(item.id)
            Kind.SONG -> return
        }
        // Tracks are queued as a whole, so fetch an album or playlist in one go.
        val pageSize = if (item.kind == Kind.ARTIST) PAGE else QUEUE_LIMIT
        screens.add(Screen.Detail(item, list(session, query, pageSize).apply { takeFocus = true }))
    }

    /** Hands [onTracks] the songs from [index] in the Songs tab onwards, however they were paged. */
    fun songsFrom(index: Int, onTracks: (List<Track>) -> Unit) {
        val session = session ?: return
        songsJob?.cancel()
        songsJob = viewModelScope.launch {
            try {
                onTracks(client.page(session, Query.Songs, index, QUEUE_LIMIT).items.mapNotNull { it.track })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Play what is already on screen instead.
                onTracks(tabs.getValue(Tab.SONGS).items.loadedFrom(index).mapNotNull { it.track })
            }
        }
    }

    /** Up to [limit] songs like [songId], for adding to the queue. */
    suspend fun similarSongs(songId: String, limit: Int): List<Track> =
        client.similarSongs(checkNotNull(session), songId, limit)

    /** Songs picked from the whole library, as many as are queued in one go. */
    suspend fun randomSongs(): List<Track> = songs(checkNotNull(session), Query.RandomSongs(), 0, QUEUE_LIMIT)

    /** The songs from row [index] of [tab] onwards, in the order the list has them. */
    suspend fun songsInOrder(tab: Tab, index: Int): List<Track> {
        val session = checkNotNull(session)
        return when (tab) {
            Tab.SONGS -> songs(session, Query.Songs, index, QUEUE_LIMIT)
            Tab.FAVORITES -> songsOf(tabs.getValue(tab).items.loadedFrom(index), QUEUE_LIMIT) { songs(session, it) }
            Tab.ALBUMS, Tab.PLAYLISTS -> {
                val found = mutableListOf<Track>()
                var next = index
                do {
                    val page = client.page(session, tab.query, next, PAGE)
                    found += songsOf(page.items, QUEUE_LIMIT - found.size) { songs(session, it) }
                    next += page.items.size
                } while (found.size < QUEUE_LIMIT && page.items.isNotEmpty() && next < page.total)
                found
            }
            Tab.ARTISTS -> emptyList()
        }
    }

    /** A song from [item], which the highlighted row stands for, then a mix from everything on [tab]. */
    suspend fun songsShuffled(tab: Tab, item: LibraryItem): List<Track> {
        val session = checkNotNull(session)
        val first = songs(session, item).randomOrNull()
        val pool = when (tab) {
            // Every song is on an album, so both of these draw from the whole library.
            Tab.SONGS, Tab.ALBUMS -> songs(session, Query.RandomSongs(), 0, QUEUE_LIMIT)
            Tab.PLAYLISTS -> {
                val playlists = client.page(session, Query.Playlists, 0, EVERYTHING).items
                songsOf(playlists, Int.MAX_VALUE) { songs(session, Query.PlaylistTracks(it.id), 0, EVERYTHING) }
            }
            Tab.FAVORITES -> {
                val others = tabs.getValue(tab).items.loadedFrom(0).filter { it.kind != Kind.SONG }
                // The tab holds only so many songs, so those are asked for again, from all of them.
                songs(session, Query.RandomSongs(favoritesOnly = true), 0, QUEUE_LIMIT) +
                    songsOf(others, Int.MAX_VALUE) { songs(session, it) }
            }
            Tab.ARTISTS -> emptyList()
        }
        return shuffledFrom(first, pool, QUEUE_LIMIT, Track::id)
    }

    /** A mix drawn from the whole of a playlist or album that is too long to be queued in one go. */
    suspend fun songsShuffled(item: LibraryItem): List<Track> {
        val session = checkNotNull(session)
        val query = tracksQuery(item) ?: return emptyList()
        return shuffledFrom(null, songs(session, query, 0, EVERYTHING), QUEUE_LIMIT, Track::id)
    }

    private fun tracksQuery(item: LibraryItem): Query? = when (item.kind) {
        Kind.ALBUM -> Query.AlbumTracks(item.id)
        Kind.PLAYLIST -> Query.PlaylistTracks(item.id)
        else -> null
    }

    private suspend fun songs(session: Session, query: Query, start: Int, limit: Int): List<Track> =
        client.page(session, query, start, limit).items.mapNotNull { it.track }

    /** The songs a row stands for: itself, or those of an album or playlist. Artists are left out. */
    private suspend fun songs(session: Session, item: LibraryItem): List<Track> {
        item.track?.let { return listOf(it) }
        return tracksQuery(item)?.let { songs(session, it, 0, QUEUE_LIMIT) }.orEmpty()
    }

    /** Opens the queueing menu for a song, album or playlist. */
    fun openMenu(item: LibraryItem) {
        if (item.kind != Kind.ARTIST) menuFor = item
    }

    /** Hands [onTracks] the songs that [item] stands for, or null if they couldn't be fetched. */
    fun tracksOf(item: LibraryItem, onTracks: (List<Track>?) -> Unit) {
        item.track?.let { return onTracks(listOf(it)) }
        val session = session ?: return
        val query = tracksQuery(item) ?: return
        viewModelScope.launch {
            val tracks = try {
                songs(session, query, 0, QUEUE_LIMIT)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            onTracks(tracks)
        }
    }

    fun showNowPlaying(from: Opener) {
        if (screens.last() == Screen.NowPlaying) return
        openedBy[Screen.NowPlaying] = from
        screens.add(Screen.NowPlaying)
    }

    fun showQueue() {
        openedBy[Screen.Queue] = Opener.QUEUE
        screens.add(Screen.Queue)
    }

    /** Leaves the player screens, once there is nothing left to show on them. */
    fun closePlayer() {
        // With nothing playing, the buttons that led here are gone.
        openedBy.remove(Screen.NowPlaying)
        openedBy.remove(Screen.Queue)
        while (screens.last() == Screen.NowPlaying || screens.last() == Screen.Queue) back()
    }

    fun showSearch() {
        searchFocus = null
        openedBy[Screen.Search] = Opener.SEARCH
        screens.add(Screen.Search)
    }

    /** Returns false on the first screen, where Back should leave the app. */
    fun back(): Boolean {
        if (screens.size == 1) return false
        val left = screens.removeAt(screens.lastIndex)
        refocus = openedBy.remove(left)
        // Focus goes back to the button that was pressed where there was one, else to the list.
        val toList = refocus == null
        if (toList) (screens.last() as? Screen.Detail)?.let { it.list.takeFocus = true }
        if (toList && screens.last() == Screen.Library) tabs.getValue(tab).takeFocus = true
        // Search would otherwise start over in its box.
        if (!toList && screens.last() == Screen.Search && searchFocus == null) searchFocus = ""
        if (screens.last() == Screen.Home) {
            // Coming back from the library is a fresh visit; anything else returns to the same place.
            if (left == Screen.Library) {
                homeSpot = HomeSpot.Play
                pickFeatured()
            }
            homeTakeFocus = toList
        }
        return true
    }

    /** Moves the current tab's list to the first name starting with [letter]. */
    fun jumpTo(letter: Char) {
        val session = session ?: return
        val state = tabs.getValue(tab)
        val total = state.items.total ?: return
        val query = tab.query
        jumpJob?.cancel()
        jumpJob = viewModelScope.launch {
            try {
                val index = client.indexOfLetter(session, query, letter, total).coerceIn(0, (total - 1).coerceAtLeast(0))
                state.items.need(index)
                state.focused = index
                state.scroll.scrollToItem(index)
                state.takeFocus = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The list is still where it was, which says enough.
            }
        }
    }

    fun type(term: String) {
        search = term
        searchJob?.cancel()
        searchFailed = false
        val session = session
        if (session == null || term.isBlank()) {
            results = null
            searching = false
            return
        }
        searching = true
        searchJob = viewModelScope.launch {
            // Wait for a pause in typing before asking the server.
            delay(500)
            try {
                results = listOf("Artists" to Kind.ARTIST, "Albums" to Kind.ALBUM, "Songs" to Kind.SONG)
                    .map { (label, kind) -> label to client.page(session, Query.Search(kind, term.trim()), 0, 20).items }
                    .filter { it.second.isNotEmpty() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                searchFailed = true
            }
            searching = false
        }
    }

    private fun list(session: Session, query: Query, pageSize: Int = PAGE) =
        ListState(PagedList(viewModelScope, pageSize) { start, limit -> client.page(session, query, start, limit) })
            .also { it.items.need(0) }

    private companion object {
        const val PAGE = 60
        const val HOME_ROW = 20

        /** More than any one list holds. */
        const val EVERYTHING = 10_000
    }
}
