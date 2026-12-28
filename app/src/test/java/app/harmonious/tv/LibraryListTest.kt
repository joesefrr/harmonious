package app.harmonious.tv

import app.harmonious.tv.data.Kind
import app.harmonious.tv.data.LibraryItem
import app.harmonious.tv.data.Page
import app.harmonious.tv.data.PagedList
import app.harmonious.tv.data.firstIndexAtOrAfter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryListTest {
    private val names = listOf("21", "apple", "Banana", "cherry", "Cocoa", "melon")

    private fun indexOf(letter: Char) = runBlocking { firstIndexAtOrAfter(letter, names.size) { names[it] } }

    @Test
    fun letterJumpFindsFirstNameAtOrAfterIt() {
        assertEquals(0, indexOf('#'))
        assertEquals(1, indexOf('A'))
        assertEquals(3, indexOf('C'))
        assertEquals(5, indexOf('D'))
        assertEquals(names.size, indexOf('Z'))
    }

    @Test
    fun pagedListLoadsOnlyWhatIsAskedFor() {
        val starts = mutableListOf<Int>()
        val list = PagedList(CoroutineScope(Dispatchers.Unconfined), pageSize = 10) { start, limit ->
            starts += start
            Page((start until start + limit).map { LibraryItem("$it", Kind.ALBUM, "Album $it", "", null) }, total = 500)
        }
        list.need(0)
        list.need(5)
        list.need(437)

        assertEquals(listOf(0, 430), starts)
        assertEquals(500, list.total)
        assertEquals("Album 437", list[437]?.title)
        assertNull(list[200])
        assertEquals(listOf("437", "438", "439"), list.loadedFrom(437).map { it.id })
    }
}
