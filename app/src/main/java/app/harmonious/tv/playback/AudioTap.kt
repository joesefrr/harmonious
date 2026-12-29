package app.harmonious.tv.playback

import android.content.Context
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import app.harmonious.tv.data.SampleHistory
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Lets the visualizer hear the app's own player, which needs no microphone permission.
 * The player and the screen share a process, so the samples are simply kept here.
 */
object AudioTap {
    /** Samples are only copied while something is drawing them. */
    @Volatile
    var listening = false
        set(value) {
            field = value
            if (!value) history.clear()
        }

    // Enough for the few hundred milliseconds that sound is produced ahead of being heard, with room to spare.
    internal val history = SampleHistory(1 shl 18)

    private class Position(val us: Long, val atMs: Long)

    @Volatile
    private var position: Position? = null

    internal fun heard(us: Long) {
        position = Position(us, SystemClock.elapsedRealtime())
    }

    internal fun forget() {
        history.clear()
        position = null
    }

    /** Fills [window] with what is being heard now and returns its sample rate, or 0 if that isn't known. */
    fun read(window: FloatArray): Int {
        val last = position ?: return 0
        // The player reports its position often; fill in the little time since it last did.
        val since = (SystemClock.elapsedRealtime() - last.atMs).coerceIn(0, 100)
        return history.read(last.us + since * 1000, window)
    }
}

/** The usual renderers, with [AudioTap] listening in on the way to the speakers. */
@OptIn(UnstableApi::class)
class TappedRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink? =
        super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)?.let(::TappedAudioSink)
}

@OptIn(UnstableApi::class)
private class TappedAudioSink(sink: AudioSink) : ForwardingAudioSink(sink) {
    private var encoding = C.ENCODING_INVALID
    private var channels = 0
    private var sampleRate = 0

    /** The buffer last copied; one that isn't taken in full is offered again. */
    private var copiedUs = C.TIME_UNSET
    private var chunk = FloatArray(0)

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        val format = audioSinkConfig.format
        val pcm = format.sampleMimeType == MimeTypes.AUDIO_RAW
        encoding = if (pcm) format.pcmEncoding else C.ENCODING_INVALID
        channels = format.channelCount
        sampleRate = format.sampleRate
        super.configure(audioSinkConfig)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (AudioTap.listening && presentationTimeUs != copiedUs) {
            copiedUs = presentationTimeUs
            copy(buffer.duplicate().order(ByteOrder.nativeOrder()), presentationTimeUs)
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    /** Mixes the channels into one and keeps it. */
    private fun copy(data: ByteBuffer, startUs: Long) {
        val bytes = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return
        }
        if (channels <= 0 || sampleRate <= 0) return
        val frames = data.remaining() / (bytes * channels)
        if (chunk.size < frames) chunk = FloatArray(frames)
        var at = data.position()
        for (frame in 0 until frames) {
            var sum = 0f
            repeat(channels) {
                sum += when (encoding) {
                    C.ENCODING_PCM_16BIT -> data.getShort(at) / 32768f
                    // The top two of the three bytes are as fine as a picture needs.
                    C.ENCODING_PCM_24BIT -> data.getShort(at + 1) / 32768f
                    C.ENCODING_PCM_32BIT -> data.getInt(at) / 2147483648f
                    else -> data.getFloat(at)
                }
                at += bytes
            }
            chunk[frame] = sum / channels
        }
        AudioTap.history.write(chunk, frames, startUs, sampleRate)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long =
        super.getCurrentPositionUs(sourceEnded).also {
            if (it != AudioSink.CURRENT_POSITION_NOT_SET) AudioTap.heard(it)
        }

    // Seeking and stopping throw away what was waiting to be played.
    override fun flush() {
        copiedUs = C.TIME_UNSET
        AudioTap.forget()
        super.flush()
    }

    override fun reset() {
        copiedUs = C.TIME_UNSET
        AudioTap.forget()
        super.reset()
    }
}
