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
import app.harmonious.tv.data.SIMILAR_COUNT
import app.harmonious.tv.data.Track
import app.harmonious.tv.data.notQueued
import app.harmonious.tv.playback.PlaybackService
import app.harmonious.tv.playback.isNetworkError
import app.harmonious.tv.playback.toMediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class NowPlaying(
    /** The song's ID on the server. */
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val track: Int,
    val trackCount: Int,
    val playing: Boolean,
    val buffering: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val artUrl: String?,
    val shuffled: Boolean,
    /** One of the Player.REPEAT_MODE constants. */
    val repeat: Int,
)

/** One place in the queue. [key] stays with it as it moves, even if the same song is queued twice. */
data class QueueEntry(val key: String, val title: String, val artist: String, val artUrl: String?)

/** The screen's view of the player that lives in [PlaybackService]. */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    var nowPlaying by mutableStateOf<NowPlaying?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** The songs in the order they play. */
    var queue by mutableStateOf<List<QueueEntry>>(emptyList())
        private set

    /** Says briefly that something was done, where the screen wouldn't otherwise show it. */
    var notice by mutableStateOf<String?>(null)
        private set
    private var noticeJob: Job? = null
    private var fetchJob: Job? = null
    private var similarJob: Job? = null

    private val future = MediaController.Builder(
        application,
        SessionToken(application, ComponentName(application, PlaybackService::class.java)),
    ).buildAsync()
    private val controller: MediaController?
        get() = if (future.isDone && !future.isCancelled) runCatching { future.get() }.getOrNull() else null

    init {
        future.addListener({
            controller?.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    if (events.contains(Player.EVENT_TIMELINE_CHANGED)) refreshQueue()
                    refresh()
                }

                override fun onPlayerError(e: PlaybackException) {
                    error = if (isNetworkError(e.errorCode)) {
                        "Lost the connection to the server."
                    } else {
                        "Couldn't play that track (${e.errorCodeName})."
                    }
                }

                // Trying again, or moving to another song, puts an old error away.
                override fun onPlayerErrorChanged(e: PlaybackException?) {
                    if (e == null) error = null
                }
            })
            refreshQueue()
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

    /** Where the song is right now, for things that need it more often than [nowPlaying] is read. */
    fun position(): Long = controller?.currentPosition?.coerceAtLeast(0) ?: 0

    /** [shuffle] turns shuffle on or off; null leaves it as it is. */
    fun play(tracks: List<Track>, startAt: Int = 0, shuffle: Boolean? = null) {
        // What was asked for last wins over anything still being fetched.
        fetchJob?.cancel()
        cancelSimilar()
        error = null
        controller?.run {
            // With shuffle on, what was chosen plays first and the rest are shuffled after it.
            val shuffled = shuffle ?: shuffleModeEnabled
            shuffleModeEnabled = false
            setMediaItems(tracks.map { it.toMediaItem() }, startAt, 0)
            shuffleModeEnabled = shuffled
            prepare()
            play()
        }
    }

    /** Plays what [fetch] comes back with, saying [done] once it has started. */
    fun playWhenReady(shuffle: Boolean, done: String, fetch: suspend () -> List<Track>) {
        fetchJob?.cancel()
        say("Getting the songs…")
        fetchJob = viewModelScope.launch {
            val tracks = try {
                fetch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say("Couldn't get the songs from the server.")
                return@launch
            }
            if (tracks.isEmpty()) {
                say("There is nothing to play there.")
                return@launch
            }
            play(tracks, shuffle = shuffle)
            say(done)
        }
    }

    fun playNext(tracks: List<Track>) = enqueue(tracks, "Playing next") { it.currentMediaItemIndex + 1 }

    fun addToQueue(tracks: List<Track>) = enqueue(tracks, "Added to the queue") { it.mediaItemCount }

    private fun enqueue(tracks: List<Track>, done: String, at: (Player) -> Int) {
        val player = controller ?: return
        if (tracks.isEmpty()) return
        if (player.mediaItemCount == 0) {
            play(tracks)
            return
        }
        player.addMediaItems(at(player), tracks.map { it.toMediaItem() })
        say("$done: ${if (tracks.size == 1) tracks.first().title else "${tracks.size} songs"}")
    }

    /**
     * Adds songs like the current one to the end of the queue. [fetch] is given that song's ID and how many
     * to ask for. Pressing again before it has finished does nothing.
     */
    fun addSimilar(fetch: suspend (String, Int) -> List<Track>) {
        if (similarJob?.isActive == true) return
        val player = controller ?: return
        val songId = player.currentMediaItem?.mediaId ?: return
        // Enough that there are still new ones if every queued song comes back.
        val limit = player.mediaItemCount + SIMILAR_COUNT
        say(FINDING_SIMILAR, stays = true)
        similarJob = viewModelScope.launch {
            val found = try {
                fetch(songId, limit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say("Couldn't get similar songs from the server.")
                return@launch
            }
            // The queue may have been edited while the server was answering.
            val queued = List<Any?>(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }.toSet()
            val added = notQueued(found, queued, SIMILAR_COUNT, Track::id)
            if (added.isEmpty()) {
                say("No more similar songs to add")
                return@launch
            }
            player.addMediaItems(player.mediaItemCount, added.map { it.toMediaItem() })
            say("Added ${added.size} similar song${if (added.size == 1) "" else "s"}")
        }
    }

    /** Songs still being found belong to the queue they were asked for, not to a new one. */
    private fun cancelSimilar() {
        similarJob?.cancel()
        if (notice == FINDING_SIMILAR) notice = null
    }

    /** With [stays], the message is left up until another replaces it. */
    fun say(message: String, stays: Boolean = false) {
        notice = message
        noticeJob?.cancel()
        if (stays) return
        noticeJob = viewModelScope.launch {
            delay(3_000)
            notice = null
        }
    }

    fun playAt(index: Int) {
        controller?.run {
            seekTo(index, 0)
            if (playbackState == Player.STATE_IDLE) prepare()
            play()
        }
    }

    fun move(from: Int, to: Int) {
        controller?.run { if (from in 0 until mediaItemCount && to in 0 until mediaItemCount) moveMediaItem(from, to) }
    }

    fun remove(index: Int) {
        controller?.run { if (index in 0 until mediaItemCount) removeMediaItem(index) }
    }

    fun seekBy(deltaMs: Long) {
        controller?.run {
            val end = duration.takeIf { it > 0 } ?: return
            seekTo((currentPosition + deltaMs).coerceIn(0, end))
            refresh()
        }
    }

    fun toggleShuffle() {
        controller?.run { shuffleModeEnabled = !shuffleModeEnabled }
    }

    /** Off, then the whole queue, then the one song. */
    fun cycleRepeat() {
        controller?.run {
            repeatMode = when (repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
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
        fetchJob?.cancel()
        cancelSimilar()
        controller?.run {
            stop()
            clearMediaItems()
        }
        error = null
    }

    private fun refreshQueue() {
        val player = controller ?: return
        val seen = HashMap<String, Int>()
        queue = List(player.mediaItemCount) { index ->
            val item = player.getMediaItemAt(index)
            val copy = seen.merge(item.mediaId, 1, Int::plus)
            QueueEntry(
                key = "${item.mediaId}#$copy",
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                artUrl = item.mediaMetadata.artworkUri?.toString(),
            )
        }
    }

    private fun refresh() {
        val player = controller ?: return
        val item = player.currentMediaItem
        nowPlaying = item?.let {
            NowPlaying(
                id = it.mediaId,
                title = it.mediaMetadata.title?.toString().orEmpty(),
                artist = it.mediaMetadata.artist?.toString().orEmpty(),
                album = it.mediaMetadata.albumTitle?.toString().orEmpty(),
                track = player.currentMediaItemIndex + 1,
                trackCount = player.mediaItemCount,
                playing = player.isPlaying,
                buffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = player.duration.coerceAtLeast(0),
                artUrl = it.mediaMetadata.artworkUri?.toString(),
                shuffled = player.shuffleModeEnabled,
                repeat = player.repeatMode,
            )
        }
    }

    override fun onCleared() {
        MediaController.releaseFuture(future)
    }

    private companion object {
        const val FINDING_SIMILAR = "Finding similar songs…"
    }
}
