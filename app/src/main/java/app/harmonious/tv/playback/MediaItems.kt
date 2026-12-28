package app.harmonious.tv.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import app.harmonious.tv.data.Track

/** Request metadata key for the stream's type: the item's own MIME type doesn't cross to the service. */
const val EXTRA_MIME_TYPE = "mimeType"
const val EXTRA_ALBUM_ID = "albumId"
const val EXTRA_TRACK_GAIN = "trackGain"
const val EXTRA_ALBUM_GAIN = "albumGain"

fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setRequestMetadata(
        MediaItem.RequestMetadata.Builder()
            .setMediaUri(Uri.parse(streamUrl))
            .setExtras(extras())
            .build(),
    )
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(Uri.parse(artUrl))
            .build(),
    )
    .build()

/** What the service needs to know about a song beyond what is shown. */
private fun Track.extras() = Bundle().also { extras ->
    // A transcoded stream's URL doesn't say it is HLS, so say it here.
    if (transcoded) extras.putString(EXTRA_MIME_TYPE, MimeTypes.APPLICATION_M3U8)
    albumId?.let { extras.putString(EXTRA_ALBUM_ID, it) }
    trackGainDb?.let { extras.putFloat(EXTRA_TRACK_GAIN, it) }
    albumGainDb?.let { extras.putFloat(EXTRA_ALBUM_GAIN, it) }
}
