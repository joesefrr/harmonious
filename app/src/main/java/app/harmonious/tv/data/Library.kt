package app.harmonious.tv.data

enum class Kind { ALBUM, ARTIST, SONG, PLAYLIST }

/** One row in a list: an album, artist, song or playlist. */
data class LibraryItem(
    val id: String,
    val kind: Kind,
    val title: String,
    val subtitle: String,
    /** Null when the server has no picture for it. */
    val artUrl: String?,
    /** Set for songs, which can be played as they are. */
    val track: Track? = null,
)

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val artUrl: String,
    val streamUrl: String,
    /** True when the server converts the file, delivered as HLS. */
    val transcoded: Boolean,
    val albumId: String? = null,
    /** How many dB to change the volume by, to match other songs or other albums; null if the server can't say. */
    val trackGainDb: Float? = null,
    val albumGainDb: Float? = null,
)

/** What to list. The result of each can be fetched a page at a time. */
sealed interface Query {
    data object Albums : Query
    data object Artists : Query
    data object Songs : Query
    data object Playlists : Query

    /** Everything marked as a favorite, of every kind, fetched in one go. */
    data object Favorites : Query

    /** Songs in no particular order, a fresh pick each time. */
    data class RandomSongs(val favoritesOnly: Boolean = false) : Query

    /** The home screen's rows: songs by play count, a random pick of albums, and albums by release. */
    data object MostPlayed : Query
    data object Explore : Query
    data object NewReleases : Query
    data class ArtistAlbums(val artistId: String) : Query
    data class AlbumTracks(val albumId: String) : Query
    data class PlaylistTracks(val playlistId: String) : Query
    data class Search(val kind: Kind, val term: String) : Query
}

/** The song in the home screen's banner, and the album it is from where the server knows it. */
data class Featured(val song: LibraryItem, val album: LibraryItem?, val favorite: Boolean)

data class Page(val items: List<LibraryItem>, val total: Int)
