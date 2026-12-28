package app.harmonious.tv.ui.library

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.harmonious.tv.data.Album
import app.harmonious.tv.data.JellyfinClient
import app.harmonious.tv.data.Session
import app.harmonious.tv.data.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.exception.ApiClientException

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val client = JellyfinClient(application)

    /** Null while loading. */
    var albums by mutableStateOf<List<Album>?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var loadedFor: Session? = null
    private var trackJob: Job? = null

    fun load(session: Session, again: Boolean = false) {
        if (session == loadedFor && !again) return
        loadedFor = session
        albums = null
        error = null
        viewModelScope.launch {
            request("Couldn't load your albums.") { albums = client.albums(session) }
        }
    }

    /** Fetches an album's tracks and hands them to [onTracks]; a newer choice replaces an older one. */
    fun open(session: Session, album: Album, onTracks: (List<Track>) -> Unit) {
        trackJob?.cancel()
        error = null
        trackJob = viewModelScope.launch {
            request("Couldn't open ${album.title}.") {
                val tracks = client.tracks(session, album)
                if (tracks.isEmpty()) error = "${album.title} has no tracks." else onTracks(tracks)
            }
        }
    }

    private suspend fun request(failure: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiClientException) {
            error = failure
        }
    }
}
