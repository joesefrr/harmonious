package app.harmonious.tv.data

/**
 * [current] put back in the order of [original], for turning shuffle off. Items removed meanwhile
 * stay removed; ones added meanwhile stay behind the item they currently follow.
 */
fun <T> restoreOrder(current: List<T>, original: List<T>): List<T> {
    val places = HashMap<T, ArrayDeque<Int>>()
    original.forEachIndexed { index, item -> places.getOrPut(item) { ArrayDeque() }.add(index) }
    var previous = -1
    return current
        .map { item ->
            val place = places[item]?.removeFirstOrNull()
            if (place != null) previous = place
            item to previous
        }
        // A stable sort, so added items keep following their neighbour.
        .sortedBy { it.second }
        .map { it.first }
}
