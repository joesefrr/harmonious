package app.harmonious.tv.data

import kotlin.math.pow

/**
 * The player volume, from 0 to 1, that evens out a song's loudness.
 *
 * With [partOfAlbum] the album's gain is used, so that quiet and loud songs on it stay that way.
 * The player can only turn a song down, so one that would need turning up plays as it is.
 */
fun normalizedVolume(trackGainDb: Float?, albumGainDb: Float?, partOfAlbum: Boolean): Float {
    val gain = (if (partOfAlbum) albumGainDb ?: trackGainDb else trackGainDb) ?: return 1f
    return 10f.pow(gain.coerceAtMost(0f) / 20f)
}
