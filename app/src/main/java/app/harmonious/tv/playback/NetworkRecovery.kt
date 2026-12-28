package app.harmonious.tv.playback

import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import app.harmonious.tv.data.retryDelayMs

/** After the network drops, keeps trying to carry on from where the song stopped. */
@OptIn(UnstableApi::class)
class NetworkRecovery(private val player: Player) : Player.Listener {
    private val handler = Handler(player.applicationLooper)
    private var attempt = 0
    private val retry = Runnable { if (player.playerError != null) player.prepare() }

    override fun onPlayerError(error: PlaybackException) {
        val status = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        if (!isNetworkError(error.errorCode, status)) return
        val wait = retryDelayMs(attempt) ?: return
        attempt++
        handler.removeCallbacks(retry)
        handler.postDelayed(retry, wait)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) reset()
    }

    // Another song, or an emptied queue, starts the count again.
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = reset()

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (timeline.isEmpty) reset()
    }

    fun reset() {
        attempt = 0
        handler.removeCallbacks(retry)
    }
}
