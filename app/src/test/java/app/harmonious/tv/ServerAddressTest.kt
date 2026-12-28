package app.harmonious.tv

import app.harmonious.tv.data.isSupportedServerVersion
import app.harmonious.tv.data.serverAddressCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerAddressTest {
    @Test
    fun bareHostTriesHttpsHttpThenDefaultPort() {
        assertEquals(
            listOf("https://nas.local", "http://nas.local", "http://nas.local:8096"),
            serverAddressCandidates(" nas.local/ "),
        )
    }

    @Test
    fun givenPortAndPathAreKept() {
        assertEquals(
            listOf("https://10.0.0.2:8920/jf", "http://10.0.0.2:8920/jf"),
            serverAddressCandidates("10.0.0.2:8920/jf"),
        )
    }

    @Test
    fun givenSchemeIsRespected() {
        assertEquals(listOf("http://nas:8096"), serverAddressCandidates("HTTP://nas:8096/"))
    }

    @Test
    fun rejectsNonAddresses() {
        assertTrue(serverAddressCandidates("").isEmpty())
        assertTrue(serverAddressCandidates("my server").isEmpty())
        assertTrue(serverAddressCandidates("ftp://nas").isEmpty())
    }

    @Test
    fun requiresJellyfin109() {
        assertTrue(isSupportedServerVersion("10.9.0"))
        assertTrue(isSupportedServerVersion("10.11.3"))
        assertTrue(isSupportedServerVersion("12.0"))
        assertFalse(isSupportedServerVersion("10.8.13"))
        assertFalse(isSupportedServerVersion(null))
        assertFalse(isSupportedServerVersion("garbage"))
    }
}
