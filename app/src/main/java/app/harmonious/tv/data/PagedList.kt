package app.harmonious.tv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A list of any length that loads only the pages being looked at. Its size is known after the first
 * page, so the screen can jump straight to any position.
 */
class PagedList(
    private val scope: CoroutineScope,
    private val pageSize: Int = 60,
    private val fetch: suspend (start: Int, limit: Int) -> Page,
) {
    /** Null until the first page has arrived. */
    var total by mutableStateOf<Int?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    private val pages = mutableStateMapOf<Int, List<LibraryItem>>()
    private val loading = mutableSetOf<Int>()

    operator fun get(index: Int): LibraryItem? = pages[index / pageSize]?.getOrNull(index % pageSize)

    /** The loaded items from [index] to the end of its page. */
    fun loadedFrom(index: Int): List<LibraryItem> = pages[index / pageSize]?.drop(index % pageSize).orEmpty()

    /** Asks for the page holding [index], unless it is here or on its way. */
    fun need(index: Int) {
        val page = index / pageSize
        if (page in pages || !loading.add(page)) return
        scope.launch {
            try {
                val result = fetch(page * pageSize, pageSize)
                pages[page] = result.items
                total = result.total
                failed = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            } finally {
                loading.remove(page)
            }
        }
    }

    fun retry() {
        failed = false
        need(0)
    }
}
