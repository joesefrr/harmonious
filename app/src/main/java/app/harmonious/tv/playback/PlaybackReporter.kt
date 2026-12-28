package app.harmonious.tv.playback

import android.os.Handler
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import app.harmonious.tv.data.JellyfinClient
import app.harmonious.tv.data.PlaybackState
import app.harmonious.tv.data.Session
import app.harmonious.tv.data.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

private const val TICK_MS = 1_000L
private const val TICKS_PER_REPORT = 10

/** Tells the server what is playing, so that play counts and recently played stay right. */
class PlaybackReporter(
    private val player: Player,
    private val client: JellyfinClient,
    private val store: SessionStore,
) : Player.Listener {
    /** The song the server has been told about and not yet told has stopped. */
    private class Reported(val session: Session, var state: PlaybackState)

    private var reported: Reported? = null
    private val handler = Handler(player.applicationLooper)
    private var ticks = 0

    // One at a time and in order. Not tied to the service, so the last report still goes out as it ends.
    private val outbox = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (send in outbox) runCatching { send() }
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            remember()
            if (++ticks >= TICKS_PER_REPORT) progress()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        val current = reported ?: return
        // A song repeating itself counts as played again.
        val left = reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION ||
            newPosition.mediaItem?.mediaId != current.state.songId
        if (left) stop(oldPosition.positionMs)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        val item = player.currentMediaItem
        val current = reported
        // After an error the song is still the one being played: it may yet carry on.
        val finished = player.playbackState == Player.STATE_ENDED ||
            (player.playbackState == Player.STATE_IDLE && player.playerError == null)
        if (current != null && (finished || item?.mediaId != current.state.songId)) {
            remember()
            stop()
        }

        if (reported == null) {
            if (player.isPlaying && item != null) start()
        } else if (events.containsAny(Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_POSITION_DISCONTINUITY)) {
            remember()
            progress()
        }
    }

    private fun start() {
        val item = player.currentMediaItem ?: return
        val session = store.load() ?: return
        val state = PlaybackState(
            songId = item.mediaId,
            positionMs = player.currentPosition.coerceAtLeast(0),
            paused = false,
            transcoded = item.localConfiguration?.mimeType == MimeTypes.APPLICATION_M3U8,
        )
        reported = Reported(session, state)
        ticks = 0
        outbox.trySend { client.reportStart(session, state) }
        handler.postDelayed(tick, TICK_MS)
    }

    /** Notes the position while the song is current, for when it no longer is. */
    private fun remember() {
        val current = reported ?: return
        if (player.currentMediaItem?.mediaId != current.state.songId) return
        current.state = current.state.copy(
            positionMs = player.currentPosition.coerceAtLeast(0),
            paused = !player.isPlaying,
        )
    }

    private fun progress() {
        val current = reported ?: return
        ticks = 0
        val state = current.state
        outbox.trySend { client.reportProgress(current.session, state) }
    }

    private fun stop(positionMs: Long? = null) {
        val current = reported ?: return
        reported = null
        handler.removeCallbacks(tick)
        val state = current.state.copy(positionMs = positionMs ?: current.state.positionMs)
        outbox.trySend { client.reportStopped(current.session, state) }
    }

    fun release() {
        remember()
        stop()
        outbox.close()
    }
}
