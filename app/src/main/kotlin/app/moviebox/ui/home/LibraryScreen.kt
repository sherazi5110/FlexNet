package app.moviebox.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.moviebox.LocalGraph
import app.moviebox.ui.components.PosterCard
import app.moviebox.ui.components.WideCard
import app.moviebox.ui.theme.LocalAppearance

/** My List and watch history for the current profile. */
@Composable
fun LibraryScreen(openDetails: (String) -> Unit, play: (String, String?) -> Unit) {
    val graph = LocalGraph.current
    val data by graph.profiles.data.collectAsState()
    val w = LocalAppearance.current.posterSize.widthDp
    LazyVerticalGrid(
        columns = GridCells.Adaptive(w.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("My List", color = Color.White, style = MaterialTheme.typography.headlineMedium)
        }
        if (data.myList.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Titles you add with \"+ My List\" appear here.", color = Color(0xFFA8A8B0))
            }
        }
        items(data.myList, key = { "l" + it.providerId + it.id }) { item ->
            PosterCard(item, width = w) { openDetails(graph.cache.put(item)) }
        }
        if (data.history.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("History", color = Color.White, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 20.dp))
            }
            items(data.history, key = { "h" + it.key }, span = { GridItemSpan(2.coerceAtMost(maxLineSpan)) }) { e ->
                WideCard(e.item.title, remaining(e), e.thumbnail ?: e.item.backdrop ?: e.item.poster, if (e.upNext) null else e.progress,
                    onLongClick = { graph.profiles.removeFromHistory(e.item) }) {
                    play(graph.cache.put(e.item), e.episodeId)
                }
            }
        }
    }
}
