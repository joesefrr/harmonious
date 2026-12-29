package app.harmonious.tv.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.harmonious.tv.MainActivity
import app.harmonious.tv.data.JellyfinClient
import app.harmonious.tv.data.SessionStore
import app.harmonious.tv.data.isOnServer
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Owns the player, so that music carries on when the app is no longer on screen. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var reporter: PlaybackReporter? = null
    private var recovery: NetworkRecovery? = null

    override fun onCreate() {
        super.onCreate()
        val store = SessionStore(this)
        val client = JellyfinClient(this)

        // The token is added per request, and only to requests for the signed-in server.
        val dataSource = ResolvingDataSource.Factory(DefaultHttpDataSource.Factory()) { spec ->
            val session = store.load()
            if (session != null && isOnServer(spec.uri.toString(), session.serverUrl)) {
                spec.withAdditionalHeaders(mapOf("Authorization" to client.authorizationHeader(session)))
            } else {
                spec
            }
        }
        val player = ExoPlayer.Builder(this, TappedRenderersFactory(this))
            .setMediaSourceFactory(
                // More tries than usual, so a short drop is ridden out on what is already buffered.
                DefaultMediaSourceFactory(dataSource)
                    .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(LOAD_RETRIES)),
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(Normalization(player))
        recovery = NetworkRecovery(player).also(player::addListener)
        reporter = PlaybackReporter(player, client, store).also(player::addListener)

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        mediaSession = MediaSession.Builder(this, QueueShuffle(player))
            .setSessionActivity(openApp)
            .setCallback(Callback(store))
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = mediaSession

    override fun onDestroy() {
        // While the player can still say where it had got to.
        reporter?.release()
        recovery?.reset()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private companion object {
        const val LOAD_RETRIES = 6
    }

    private inner class Callback(private val store: SessionStore) : MediaSession.Callback {
        // Other apps have no business controlling the queue; the system's own controls do.
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            if (controller.packageName == packageName || controller.isTrusted) {
                super.onConnect(session, controller)
            } else {
                MediaSession.ConnectionResult.reject()
            }

        // Item URIs don't cross from the controller, so they arrive as request metadata.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> {
            val serverUrl = store.load()?.serverUrl
            val playable = mediaItems.mapNotNull { item ->
                val uri = item.requestMetadata.mediaUri ?: return@mapNotNull null
                if (serverUrl == null || !isOnServer(uri.toString(), serverUrl)) return@mapNotNull null
                item.buildUpon()
                    .setUri(uri)
                    .setMimeType(item.requestMetadata.extras?.getString(EXTRA_MIME_TYPE))
                    .build()
            }
            return Futures.immediateFuture(playable)
        }
    }
}
