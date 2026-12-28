package app.harmonious.tv.ui.library

import androidx.compose.runtime.Composable
import app.harmonious.tv.ui.components.IconAction
import app.harmonious.tv.ui.components.Icons

/** A heart that is filled for favorites. Ask with [LibraryViewModel.checkFavorite] before showing it. */
@Composable
fun FavoriteAction(itemId: String, library: LibraryViewModel, player: PlayerViewModel, fill: Boolean = true) {
    val favorite = library.favorites[itemId] == true
    IconAction(
        if (favorite) Icons.Favorite else Icons.FavoriteOff,
        if (favorite) "Remove from favorites" else "Add to favorites",
        { library.toggleFavorite(itemId) { player.say("Couldn't change that favorite on the server.") } },
        // The player leaves it unfilled, where a white button only ever means focus.
        on = favorite && fill,
    )
}
