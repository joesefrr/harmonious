package app.harmonious.tv.data

/** Waits between tries, in seconds: quick at first, then every half minute, about five minutes in all. */
private val retrySeconds = listOf(1, 2, 4, 8, 15) + List(9) { 30 }

/** How long to wait before try number [attempt], counting from 0; null once it is time to give up. */
fun retryDelayMs(attempt: Int): Long? = retrySeconds.getOrNull(attempt)?.let { it * 1_000L }
