package app.harmonious.tv.data

/** One line of a song's words. [startMs] is null where the lyrics aren't timed. */
data class LyricLine(val text: String, val startMs: Long?)

data class Lyrics(val lines: List<LyricLine>) {
    /** True when every line says when it is sung, so the words can follow the song. */
    val synced: Boolean = lines.isNotEmpty() && lines.all { it.startMs != null }

    /** The line being sung at [positionMs]; -1 before the first, or when the lyrics aren't timed. */
    fun lineAt(positionMs: Long): Int = if (synced) lines.indexOfLast { it.startMs!! <= positionMs } else -1
}
