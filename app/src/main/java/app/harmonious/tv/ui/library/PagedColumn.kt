package app.harmonious.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import app.harmonious.tv.data.LibraryItem

/** A paged list of rows that remembers which one had focus. */
@Composable
fun PagedColumn(
    state: ListState,
    empty: String,
    right: FocusRequester?,
    onLongClick: (item: LibraryItem) -> Unit,
    onClick: (index: Int, item: LibraryItem) -> Unit,
) {
    val items = state.items
    val total = items.total
    when {
        items.failed && total == null -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Couldn't load this from the server.", color = Color.White)
            Button(onClick = items::retry) { Text("Try again") }
        }
        total == null -> Text("Loading…", color = Color.White)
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
                    onLongClick = { if (item != null) onLongClick(item) },
                )
            }
        }
    }
}
