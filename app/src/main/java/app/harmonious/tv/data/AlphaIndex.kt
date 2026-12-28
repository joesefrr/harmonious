package app.harmonious.tv.data

/** The jump targets above a long list; '#' is everything before the letters. */
val letters: List<Char> = listOf('#') + ('A'..'Z')

private val articles = Regex("^(the|an|a) ", RegexOption.IGNORE_CASE)

/** The jump target that [title] is listed under; like the server, this looks past a leading article. */
fun letterOf(title: String): Char =
    title.replaceFirst(articles, "").firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#'

/**
 * The position of the first of [count] names, sorted ignoring case, that starts at or after
 * [letter]. Fetches only about log2(count) names through [nameAt].
 */
suspend fun firstIndexAtOrAfter(letter: Char, count: Int, nameAt: suspend (Int) -> String): Int {
    if (letter == '#') return 0
    var low = 0
    var high = count
    while (low < high) {
        val middle = (low + high) / 2
        if (nameAt(middle).lowercase() < letter.lowercase()) low = middle + 1 else high = middle
    }
    return low
}
