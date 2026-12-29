package app.harmonious.tv.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.harmonious.tv.data.LibraryItem
import app.harmonious.tv.ui.components.Icons
import coil3.compose.AsyncImage

/** A cover, or the first letter of [title] where there is none. */
@Composable
fun Cover(url: String?, title: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(title.take(1).uppercase(), color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
        if (url != null) {
            AsyncImage(url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        }
    }
}

/** What the icons at the end of a highlighted row do. */
class RowActions(val onPlay: () -> Unit, val onShuffle: () -> Unit)

/**
 * A row with its cover on the left. [item] is null while its page loads; the row can still hold
 * focus. Pressing right goes to [right], so the player is reachable from the middle of a long list.
 * With [actions], right goes through their icons first.
 */
@Composable
fun ItemRow(
    item: LibraryItem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    right: FocusRequester? = null,
    left: FocusRequester? = null,
    onLongClick: (() -> Unit)? = null,
    actions: RowActions? = null,
) {
    // The icons are beside the row rather than in it, so each can hold focus on its own.
    var rowFocused by remember { mutableStateOf(false) }
    var highlighted by remember { mutableStateOf(false) }
    val row = remember { FocusRequester() }
    val play = remember { FocusRequester() }
    val shuffle = remember { FocusRequester() }
    val showActions = actions != null && highlighted

    Box(Modifier.onFocusChanged { highlighted = it.hasFocus }) {
        // Not the library's ListItem, whose padding makes rows too tall for five to fit.
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.focusRequester(row).onFocusChanged { rowFocused = it.isFocused }.focusProperties {
                if (actions != null) this.right = play else if (right != null) this.right = right
                if (left != null) this.left = left
            }.fillMaxWidth().heightIn(min = 60.dp),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            colors = ClickableSurfaceDefaults.colors(
                // Stays marked while one of its icons has focus.
                containerColor = Color.White.copy(alpha = if (showActions) 0.18f else 0f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
            pressedContainerColor = Color.White,
            pressedContentColor = Color.Black,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        ) {
            Row(
                // Long names stop short of the icons.
                Modifier.fillMaxWidth()
                    .padding(start = 12.dp, end = if (showActions) 104.dp else 12.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(item?.artUrl, item?.title.orEmpty(), 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(item?.title ?: "Loading…", fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        item?.subtitle.orEmpty(),
                        color = LocalContentColor.current.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (showActions) {
            Row(
                // Above the row, which is drawn over its neighbours while it has focus.
                Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).zIndex(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RowIcon(
                    Icons.Play, "Play from here", actions!!.onPlay, rowFocused,
                    Modifier.focusRequester(play).focusProperties {
                        this.left = row
                        this.right = shuffle
                    },
                )
                RowIcon(
                    Icons.Shuffle, "Shuffle from here", actions.onShuffle, rowFocused,
                    Modifier.focusRequester(shuffle).focusProperties {
                        this.left = play
                        if (right != null) this.right = right
                    },
                )
            }
        }
    }
}

/** Dark while the row under it is white, light while it is not. */
@Composable
private fun RowIcon(icon: ImageVector, label: String, onClick: () -> Unit, onWhite: Boolean, modifier: Modifier) {
    val tint = if (onWhite) Color.Black else Color.White
    IconButton(
        onClick = onClick,
        modifier = modifier.size(36.dp),
        colors = IconButtonDefaults.colors(
            containerColor = tint.copy(alpha = if (onWhite) 0.1f else 0.18f),
            contentColor = tint,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}
