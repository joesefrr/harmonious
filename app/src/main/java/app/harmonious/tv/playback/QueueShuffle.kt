package app.harmonious.tv.playback

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import app.harmonious.tv.data.restoreOrder

/**
 * Shuffles by rearranging the queue itself, so that what the queue shows is always what plays next
 * and it can still be reordered. The player's own shuffled order is replaced with the queue's order.
 *
 * The session is given this in place of [player]. Rearranging has to happen before the player hears
 * of the change: doing it from a listener confuses the session and crashes it.
 */
@OptIn(UnstableApi::class)
class QueueShuffle(private val player: ExoPlayer) : ForwardingPlayer(player) {
    private var original = emptyList<MediaItem>()

    init {
        player.setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(0))
    }

    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        if (shuffleModeEnabled != player.shuffleModeEnabled && player.mediaItemCount > 0) {
            if (shuffleModeEnabled) shuffle() else restore()
        }
        super.setShuffleModeEnabled(shuffleModeEnabled)
    }

    private fun items() = List(player.mediaItemCount, player::getMediaItemAt)

    private fun shuffle() {
        original = items()
        val current = player.currentMediaItemIndex
        // What is playing goes first, with everything else after it.
        arrange(before = emptyList(), after = original.filterIndexed { index, _ -> index != current }.shuffled())
    }

    private fun restore() {
        val items = items()
        val restored = restoreOrder(items, original)
        val playing = items[player.currentMediaItemIndex]
        val at = restored.indexOfFirst { it === playing }
        arrange(before = restored.take(at), after = restored.drop(at + 1))
        original = emptyList()
    }

    /** Puts [before] and [after] around the current item, which carries on playing. */
    private fun arrange(before: List<MediaItem>, after: List<MediaItem>) {
        val current = player.currentMediaItemIndex
        player.replaceMediaItems(current + 1, player.mediaItemCount, after)
        player.replaceMediaItems(0, current, before)
    }
}
