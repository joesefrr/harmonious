package app.harmonious.tv

import app.harmonious.tv.data.notQueued
import org.junit.Assert.assertEquals
import org.junit.Test

class SimilarSongsTest {
    private fun added(found: List<String>, queued: Set<String>, limit: Int = 20) =
        notQueued(found, queued, limit) { it }

    @Test
    fun queuedSongsAreSkippedAndNoneIsAddedTwice() {
        assertEquals(listOf("b", "c"), added(listOf("a", "b", "b", "c"), setOf("a")))
    }

    @Test
    fun noMoreThanTheLimitIsAdded() {
        assertEquals(listOf("b", "c"), added(listOf("a", "b", "c", "d"), setOf("a"), limit = 2))
    }

    @Test
    fun nothingIsAddedWhenEverySongIsQueued() {
        assertEquals(emptyList<String>(), added(listOf("a", "b"), setOf("a", "b")))
    }
}
