package app.harmonious.tv

import app.harmonious.tv.data.canDirectPlay
import app.harmonious.tv.data.isOnServer
import app.harmonious.tv.data.withoutApiKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingTest {
    @Test
    fun commonFormatsPlayDirectly() {
        assertTrue(canDirectPlay("flac", "flac", hasAlacDecoder = false))
        assertTrue(canDirectPlay("mp3", "mp3", hasAlacDecoder = false))
        assertTrue(canDirectPlay("mov,mp4,m4a", "aac", hasAlacDecoder = false))
        assertTrue(canDirectPlay("wav", "pcm_s16le", hasAlacDecoder = false))
    }

    @Test
    fun unsupportedOrUnknownFormatsAreTranscoded() {
        assertFalse(canDirectPlay("asf", "wmav2", hasAlacDecoder = true))
        assertFalse(canDirectPlay("dsf", "dsd_lsbf", hasAlacDecoder = true))
        assertFalse(canDirectPlay("ape", "flac", hasAlacDecoder = true))
        assertFalse(canDirectPlay("flac", null, hasAlacDecoder = true))
        assertFalse(canDirectPlay(null, "flac", hasAlacDecoder = true))
    }

    @Test
    fun alacNeedsADecoder() {
        assertTrue(canDirectPlay("m4a", "alac", hasAlacDecoder = true))
        assertFalse(canDirectPlay("m4a", "alac", hasAlacDecoder = false))
    }

    @Test
    fun apiKeysAreRemovedFromUrls() {
        assertEquals("http://s/a?static=true", withoutApiKey("http://s/a?ApiKey=abc&static=true"))
        assertEquals("http://s/a", withoutApiKey("http://s/a?api_key=abc"))
    }

    @Test
    fun onlyTheSignedInServerCounts() {
        assertTrue(isOnServer("http://nas:8096/Audio/1", "http://nas:8096"))
        assertFalse(isOnServer("http://nas:8096.example.com/Audio/1", "http://nas:8096"))
        assertFalse(isOnServer("http://other/Audio/1", "http://nas:8096"))
    }
}
