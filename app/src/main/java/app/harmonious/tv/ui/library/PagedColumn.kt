package app.harmonious.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.harmonious.tv.data.LibraryItem
import app.harmonious.tv.ui.components.NavButton
import app.harmonious.tv.ui.components.TextSize

/** A paged list of rows that remembers which one had focus. */
@Composable
fun PagedColumn(
    state: ListState,
    empty: String,
    right: FocusRequester?,
    onLongClick: (item: LibraryItem) -> Unit,
    left: ((item: LibraryItem) -> FocusRequester)? = null,
    actions: ((index: Int, item: LibraryItem) -> RowActions?)? = null,
    onClick: (index: Int, item: LibraryItem) -> Unit,
) {
    val items = state.items
    val total = items.total
    when {
        items.failed && total == null -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(state.takeFocus) { if (state.takeFocus) focus.requestFocus() }
            Text("Couldn't load this from the server.", color = Color.White)
            NavButton("Try again", items::retry, Modifier.focusRequester(focus).untilKeyPress(state))
        }
        total == null -> Loading(state)
        total == 0 -> Text(empty, color = Color.White)
        else -> LazyColumn(
            Modifier.fillMaxSize(),
            state = state.scroll,
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(total) { index ->
                val item = items[index]
                val focus = remember { FocusRequester() }
                LaunchedEffect(index, item == null) { items.need(index) }
                LaunchedEffect(state.takeFocus) {
                    if (state.takeFocus && index == state.focused) {
                        focus.requestFocus()
                        state.takeFocus = false
                    }
                }
                ItemRow(
                    item,
                    onClick = { if (item != null) onClick(index, item) },
                    modifier = Modifier.focusRequester(focus).onFocusChanged { if (it.isFocused) state.focused = index },
                    right = right,
                    left = item?.let { left?.invoke(it) },
                    onLongClick = { if (item != null) onLongClick(item) },
                    actions = item?.let { actions?.invoke(index, it) },
                )
            }
        }
    }
}

/** Holds focus while a list is fetched, so that the remote doesn't seem dead. */
@Composable
private fun Loading(state: ListState) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(state.takeFocus) { if (state.takeFocus) focus.requestFocus() }
    Surface(
        onClick = {},
        modifier = Modifier.focusRequester(focus).untilKeyPress(state),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Text("Loading…", Modifier.padding(horizontal = 16.dp, vertical = 12.dp), fontSize = TextSize.body)
    }
}

/** Once the user has moved, what arrives must not pull focus back. */
private fun Modifier.untilKeyPress(state: ListState) = onPreviewKeyEvent {
    if (it.type == KeyEventType.KeyDown) state.takeFocus = false
    false
}
