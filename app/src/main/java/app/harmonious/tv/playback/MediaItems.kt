package app.harmonious.tv.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import app.harmonious.tv.data.Track

/** Request metadata key for the stream's type: the item's own MIME type doesn't cross to the service. */
const val EXTRA_MIME_TYPE = "mimeType"

fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setRequestMetadata(
        MediaItem.RequestMetadata.Builder()
            .setMediaUri(Uri.parse(streamUrl))
            // A transcoded stream's URL doesn't say it is HLS, so say it here.
            .setExtras(if (transcoded) Bundle().apply { putString(EXTRA_MIME_TYPE, MimeTypes.APPLICATION_M3U8) } else null)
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
