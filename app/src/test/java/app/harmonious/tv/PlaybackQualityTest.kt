package app.harmonious.tv

import androidx.media3.common.PlaybackException
import app.harmonious.tv.data.normalizedVolume
import app.harmonious.tv.data.retryDelayMs
import app.harmonious.tv.playback.isNetworkError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQualityTest {
    @Test
    fun gainTurnsSongsDown() {
        assertEquals(0.501f, normalizedVolume(-6f, null, partOfAlbum = false), 0.001f)
        assertEquals(1f, normalizedVolume(null, null, partOfAlbum = false), 0f)
        assertEquals(1f, normalizedVolume(4f, null, partOfAlbum = false), 0f)
    }

    @Test
    fun albumGainIsForSongsPlayedWithTheirAlbum() {
        assertEquals(0.1f, normalizedVolume(-6f, -20f, partOfAlbum = true), 0.001f)
        assertEquals(0.501f, normalizedVolume(-6f, -20f, partOfAlbum = false), 0.001f)
        assertEquals(0.501f, normalizedVolume(-6f, null, partOfAlbum = true), 0.001f)
    }

    @Test
    fun retriesGetFurtherApartThenStop() {
        assertEquals(1_000L, retryDelayMs(0))
        assertEquals(30_000L, retryDelayMs(5))
        assertNull(retryDelayMs(14))
    }

    @Test
    fun onlyNetworkTroubleIsRetried() {
        assertTrue(isNetworkError(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertTrue(isNetworkError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 503))
        assertFalse(isNetworkError(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 404))
        assertFalse(isNetworkError(PlaybackException.ERROR_CODE_DECODING_FAILED))
    }
}
