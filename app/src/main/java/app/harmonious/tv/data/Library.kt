package app.harmonious.tv.data

data class Album(val id: String, val title: String, val artist: String)

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val artUrl: String,
    val streamUrl: String,
    /** True when the server converts the file, delivered as HLS. */
    val transcoded: Boolean,
)
