package app.harmonious.tv.playback

import androidx.media3.common.PlaybackException

/**
 * Whether trying again later could help. [httpStatus] is the server's answer, where it gave one:
 * a server that is restarting says 5xx, while a missing file or a refused token won't get better.
 */
fun isNetworkError(errorCode: Int, httpStatus: Int? = null): Boolean = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    -> true
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> httpStatus != null && httpStatus >= 500
    else -> false
}
