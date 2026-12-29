package app.harmonious.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.harmonious.tv.ui.auth.TvTextField
import app.harmonious.tv.ui.components.Glass
import app.harmonious.tv.ui.components.Panel

@Composable
fun ColumnScope.Search(glass: Glass, library: LibraryViewModel, player: PlayerViewModel, right: FocusRequester?) {
    val field = remember { FocusRequester() }
    // A first visit starts in the box; coming back returns to the chosen result.
    LaunchedEffect(Unit) { if (library.searchFocus == null) field.requestFocus() }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TvTextField(
            value = library.search,
            onValueChange = library::type,
            placeholder = "Search artists, albums and songs",
            modifier = Modifier.weight(1f).focusRequester(field),
            imeAction = ImeAction.Done,
        )
        QuickActions(library, player)
    }

    glass.Panel(Modifier.weight(1f).fillMaxWidth()) {
        val results = library.results
        when {
            library.searchFailed -> Text("Search didn't reach the server.", color = Color.White)
            results == null -> Text(if (library.searching) "Searching…" else "Type to search.", color = Color.White)
            results.isEmpty() -> Text("Nothing matches.", color = Color.White)
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                state = library.searchScroll,
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                results.forEach { (label, found) ->
                    item(key = label) {
                        Text(label, Modifier.padding(12.dp, 8.dp), color = Color.White, fontSize = 18.sp)
                    }
                    items(found, key = { it.id }) { item ->
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { if (library.searchFocus == item.id) focus.requestFocus() }
                        ItemRow(
                            item,
                            onClick = { choose(item, found.drop(found.indexOf(item)), library, player) },
                            modifier = Modifier.focusRequester(focus)
                                .onFocusChanged { if (it.isFocused) library.searchFocus = item.id },
                            right = right,
                            onLongClick = { library.openMenu(item) },
                        )
                    }
                }
            }
        }
    }
}
