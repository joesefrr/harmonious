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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.harmonious.tv.data.LibraryItem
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

/**
 * A row with its cover on the left. [item] is null while its page loads; the row can still hold
 * focus. Pressing right goes to [right], so the player is reachable from the middle of a long list.
 */
@Composable
fun ItemRow(
    item: LibraryItem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    right: FocusRequester? = null,
    left: FocusRequester? = null,
    onLongClick: (() -> Unit)? = null,
) {
    // Not the library's ListItem, whose padding makes rows too tall for five to fit.
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.focusProperties {
            if (right != null) this.right = right
            if (left != null) this.left = left
        }.fillMaxWidth().heightIn(min = 60.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
            pressedContainerColor = Color.White,
            pressedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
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
}
