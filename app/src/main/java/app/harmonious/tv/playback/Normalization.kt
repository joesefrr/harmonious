package app.harmonious.tv.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import app.harmonious.tv.data.normalizedVolume

/** Sets the player's volume for each song from the server's gain data. */
class Normalization(private val player: Player) : Player.Listener {
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = apply()

    // Editing the queue can change whether the song is among others from its album.
    override fun onTimelineChanged(timeline: Timeline, reason: Int) = apply()

    private fun apply() {
        val item = player.currentMediaItem ?: return
        val extras = item.requestMetadata.extras
        val albumId = extras?.getString(EXTRA_ALBUM_ID)
        val index = player.currentMediaItemIndex
        // The queue is in playing order, shuffled or not, so its neighbours are what is heard around it.
        val partOfAlbum = albumId != null && listOf(index - 1, index + 1).any {
            it in 0 until player.mediaItemCount &&
                player.getMediaItemAt(it).requestMetadata.extras?.getString(EXTRA_ALBUM_ID) == albumId
        }
        fun gain(key: String) = extras?.takeIf { it.containsKey(key) }?.getFloat(key)
        player.volume = normalizedVolume(gain(EXTRA_TRACK_GAIN), gain(EXTRA_ALBUM_GAIN), partOfAlbum)
    }
}
