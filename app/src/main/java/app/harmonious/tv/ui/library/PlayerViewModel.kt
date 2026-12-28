package app.harmonious.tv.ui.library

import android.app.Application
import android.content.ComponentName
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.harmonious.tv.data.Track
import app.harmonious.tv.playback.PlaybackService
import app.harmonious.tv.playback.toMediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class NowPlaying(
    val title: String,
    val artist: String,
    val track: Int,
    val trackCount: Int,
    val playing: Boolean,
    val buffering: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val artUrl: String?,
)

/** The screen's view of the player that lives in [PlaybackService]. */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    var nowPlaying by mutableStateOf<NowPlaying?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val future = MediaController.Builder(
        application,
        SessionToken(application, ComponentName(application, PlaybackService::class.java)),
    ).buildAsync()
    private val controller: MediaController?
        get() = if (future.isDone && !future.isCancelled) runCatching { future.get() }.getOrNull() else null

    init {
        future.addListener({
            controller?.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = refresh()

                override fun onPlayerError(e: PlaybackException) {
                    error = "Couldn't play that track (${e.errorCodeName})."
                }
            })
            refresh()
        }, application.mainExecutor)

        // Position changes don't raise events, so read it on a timer.
        viewModelScope.launch {
            while (true) {
                delay(500)
                refresh()
            }
        }
    }

    fun play(tracks: List<Track>, startAt: Int = 0) {
        error = null
        controller?.run {
            setMediaItems(tracks.map { it.toMediaItem() }, startAt, 0)
            prepare()
            play()
        }
    }

    fun togglePlay() {
        controller?.run {
            if (isPlaying) {
                pause()
            } else {
                // After an error or the end of the queue the player needs a nudge first.
                if (playbackState == Player.STATE_IDLE) prepare()
                if (playbackState == Player.STATE_ENDED) seekTo(0, 0)
                play()
            }
        }
    }

    fun next() {
        controller?.seekToNext()
    }

    fun previous() {
        controller?.seekToPrevious()
    }

    fun stop() {
        controller?.run {
            stop()
            clearMediaItems()
        }
        error = null
    }

    private fun refresh() {
        val player = controller ?: return
        val item = player.currentMediaItem
        nowPlaying = item?.let {
            NowPlaying(
                title = it.mediaMetadata.title?.toString().orEmpty(),
                artist = it.mediaMetadata.artist?.toString().orEmpty(),
                track = player.currentMediaItemIndex + 1,
                trackCount = player.mediaItemCount,
                playing = player.isPlaying,
                buffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = player.duration.coerceAtLeast(0),
                artUrl = it.mediaMetadata.artworkUri?.toString(),
            )
        }
    }

    override fun onCleared() {
        MediaController.releaseFuture(future)
    }
}
