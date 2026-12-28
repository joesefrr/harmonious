package app.harmonious.tv

import app.harmonious.tv.data.LyricLine
import app.harmonious.tv.data.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTest {
    private val timed = Lyrics(listOf(LyricLine("one", 1_000), LyricLine("two", 5_000), LyricLine("", 9_000)))

    @Test
    fun followsTheSong() {
        assertTrue(timed.synced)
        assertEquals(-1, timed.lineAt(0))
        assertEquals(0, timed.lineAt(1_000))
        assertEquals(0, timed.lineAt(4_999))
        assertEquals(1, timed.lineAt(5_000))
        assertEquals(2, timed.lineAt(60_000))
    }

    @Test
    fun untimedWordsHaveNoCurrentLine() {
        val plain = Lyrics(listOf(LyricLine("one", null), LyricLine("two", null)))
        assertFalse(plain.synced)
        assertEquals(-1, plain.lineAt(5_000))
        assertFalse(Lyrics(emptyList()).synced)
    }
}
