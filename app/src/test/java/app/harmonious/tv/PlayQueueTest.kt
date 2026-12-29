package app.harmonious.tv

import app.harmonious.tv.data.shuffledFrom
import app.harmonious.tv.data.songsOf
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayQueueTest {
    @Test
    fun theChosenSongComesFirstAndOnlyOnce() {
        val queue = shuffledFrom("c", listOf("a", "b", "c", "a", "d"), 10, { it }, Random(1))
        assertEquals("c", queue.first())
        assertEquals(listOf("a", "b", "c", "d"), queue.sorted())
    }

    @Test
    fun theLimitCountsTheChosenSong() {
        assertEquals(3, shuffledFrom(0, (1..20).toList(), 3, { it }).size)
        assertEquals(3, shuffledFrom(null, (1..20).toList(), 3, { it }).size)
    }

    @Test
    fun songsKeepTheirOrderAndStopAtTheLimit() = runBlocking {
        val asked = mutableListOf<Int>()
        val songs = songsOf((0 until 40).toList(), 5) { album ->
            asked += album
            listOf("${album}a", "${album}b")
        }
        assertEquals(listOf("0a", "0b", "1a", "1b", "2a"), songs)
        // The rest of a long list is left alone.
        assertEquals(6, asked.size)
    }
}
