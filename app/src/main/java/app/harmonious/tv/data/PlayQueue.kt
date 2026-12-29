package app.harmonious.tv.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.random.Random

/** The most songs that are queued in one go. */
const val QUEUE_LIMIT = 500

/** How many songs one press of "Add similar" adds. */
const val SIMILAR_COUNT = 20

/** The first [limit] of [found] that aren't among the [queued] IDs, none of them twice. */
fun <T> notQueued(found: List<T>, queued: Set<Any?>, limit: Int, id: (T) -> Any?): List<T> =
    found.distinctBy(id).filter { id(it) !in queued }.take(limit)

/**
 * [first] and then a mix of [pool], at most [limit] altogether. Nothing is queued twice. With no
 * [first], the mix is all there is.
 */
fun <T> shuffledFrom(first: T?, pool: List<T>, limit: Int, id: (T) -> Any?, random: Random = Random): List<T> {
    val start = listOfNotNull(first)
    val rest = pool.distinctBy(id).filter { first == null || id(it) != id(first) }.shuffled(random)
    return start + rest.take(limit - start.size)
}

/**
 * The songs of each of [entries] in turn, until there are [limit] or the entries run out. Several
 * entries are asked for at once, as an album is only a dozen songs or so.
 */
suspend fun <E, T> songsOf(entries: List<E>, limit: Int, songs: suspend (E) -> List<T>): List<T> = coroutineScope {
    val found = mutableListOf<T>()
    for (batch in entries.chunked(AT_ONCE)) {
        if (found.size >= limit) break
        batch.map { async { songs(it) } }.awaitAll().forEach(found::addAll)
    }
    found.take(limit)
}

private const val AT_ONCE = 6
