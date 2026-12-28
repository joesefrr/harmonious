package app.harmonious.tv.data

/** Turns what someone typed with a remote into the addresses worth trying, best first. */
fun serverAddressCandidates(input: String): List<String> {
    val text = input.trim().trimEnd('/')
    if (text.isEmpty() || text.any { it.isWhitespace() }) return emptyList()

    val scheme = text.substringBefore("://", missingDelimiterValue = "").lowercase()
    if (scheme.isNotEmpty()) {
        val rest = text.substringAfter("://")
        return if ((scheme == "http" || scheme == "https") && rest.isNotEmpty()) listOf("$scheme://$rest") else emptyList()
    }

    val host = text.substringBefore('/')
    val path = text.removePrefix(host)
    val hasPort = Regex(""":\d+$""").containsMatchIn(host)
    return buildList {
        add("https://$text")
        add("http://$text")
        // 8096 is Jellyfin's default port.
        if (!hasPort) add("http://$host:8096$path")
    }
}

/** Oldest server with the lyrics and track gain data Harmonious relies on. */
const val MINIMUM_SERVER_VERSION = "10.9"

fun isSupportedServerVersion(version: String?): Boolean {
    val parts = version?.split('.')?.map { it.toIntOrNull() ?: return false } ?: return false
    if (parts.size < 2) return false
    val (major, minor) = parts
    return major > 10 || (major == 10 && minor >= 9)
}
