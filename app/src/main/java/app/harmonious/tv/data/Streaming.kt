package app.harmonious.tv.data

private val directContainers = setOf("mp3", "aac", "mp4", "m4a", "m4b", "mov", "flac", "ogg", "oga", "webm", "webma", "wav")
private val directCodecs = setOf("mp3", "aac", "flac", "opus", "vorbis")

/**
 * Whether the original file can be sent as it is. [container] may list several names, as Jellyfin
 * does ("mov,mp4,m4a"). Anything unknown is transcoded, which plays on every device.
 */
fun canDirectPlay(container: String?, codec: String?, hasAlacDecoder: Boolean): Boolean {
    val name = codec?.lowercase() ?: return false
    val supportedCodec = name in directCodecs || name.startsWith("pcm_") || (name == "alac" && hasAlacDecoder)
    return supportedCodec && container?.lowercase()?.split(',').orEmpty().any { it in directContainers }
}

/** Drops any API key from a URL; the player sends the token in a header, which doesn't end up in logs. */
fun withoutApiKey(url: String): String {
    val base = url.substringBefore('?')
    val query = url.substringAfter('?', "")
        .split('&')
        .filter { it.isNotEmpty() && !it.substringBefore('=').replace("_", "").equals("apikey", ignoreCase = true) }
    return if (query.isEmpty()) base else "$base?${query.joinToString("&")}"
}

/** Whether [url] is on the signed-in server, and so may be played and sent the token. */
fun isOnServer(url: String, serverUrl: String): Boolean = url.startsWith(serverUrl.trimEnd('/') + "/")
