package app.harmonious.tv

import app.harmonious.tv.data.restoreOrder
import app.harmonious.tv.glass.artColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueTest {
    private val original = listOf("a", "b", "c", "d")

    @Test
    fun turningShuffleOffRestoresTheOrder() {
        assertEquals(original, restoreOrder(listOf("c", "a", "d", "b"), original))
    }

    @Test
    fun removedSongsStayRemovedAndAddedOnesKeepTheirNeighbour() {
        assertEquals(listOf("a", "c", "new", "d"), restoreOrder(listOf("d", "c", "new", "a"), original))
    }

    @Test
    fun songsQueuedTwiceAreBothKept() {
        assertEquals(listOf("a", "b", "a"), restoreOrder(listOf("a", "a", "b"), listOf("a", "b", "a")))
    }

    @Test
    fun artColorFavoursColourAndStaysDarkEnoughForText() {
        val color = artColor(intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF0000.toInt()))
        val red = color shr 16 and 0xFF
        val green = color shr 8 and 0xFF
        assertTrue(red > green + 40)
        assertTrue(red <= 153)
    }
}
