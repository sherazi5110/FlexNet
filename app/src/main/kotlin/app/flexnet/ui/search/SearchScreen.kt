package app.flexnet.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.flexnet.LocalGraph
import app.flexnet.api.MediaItem
import app.flexnet.ui.components.PosterCard
import app.flexnet.ui.components.SelectChip
import app.flexnet.ui.home.Message
import app.flexnet.ui.home.selectedProvider
import app.flexnet.ui.theme.LocalAppearance
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(openDetails: (String) -> Unit, openExtensions: () -> Unit) {
    val graph = LocalGraph.current
    val providers by graph.extensions.providers.collectAsState()
    val current = selectedProvider()
    var query by rememberSaveable { mutableStateOf("") }
    var submitTick by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val w = app.flexnet.ui.theme.gridPosterWidth().value.toInt()

    LaunchedEffect(query, current?.provider?.id, submitTick) {
        val p = current?.provider ?: return@LaunchedEffect
        if (query.isBlank()) { results = emptyList(); error = null; return@LaunchedEffect }
        delay(450) // debounce typing
        loading = true; error = null
        runCatching { p.search(query.trim()) }
            .onSuccess { list -> results = list.map { it.copy(providerId = p.id) }.onEach(graph.cache::put) }
            .onFailure { results = emptyList(); error = it.message ?: "Search failed" }
        loading = false
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(w.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(app.flexnet.ui.theme.pageMargin()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear") }
                    },
                    placeholder = { Text("Search in ${current?.provider?.name ?: "an extension"}") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submitTick++ }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Text("Search in", color = Color(0xFFA8A8B0), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 6.dp, horizontal = 2.dp)) {
                    items(providers, key = { it.provider.id }) { p ->
                        SelectChip(p.provider.name, p.provider.id == current?.provider?.id) {
                            graph.profiles.updateSettings { s -> s.copy(selectedProviderId = p.provider.id) }
                        }
                    }
                }
            }
        }
        when {
            current == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                Message("No extensions enabled", "Install or enable an extension to search.", "Open Extensions", openExtensions)
            }
            loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            error != null -> item(span = { GridItemSpan(maxLineSpan) }) { Message("Search failed", error!!, "Retry") { submitTick++ } }
            query.isNotBlank() && results.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text("No results in ${current.provider.name} for \"$query\"", color = Color(0xFFA8A8B0), modifier = Modifier.padding(top = 16.dp))
            }
            else -> items(results, key = { it.providerId + it.id }) { item ->
                PosterCard(item, width = w) { openDetails(graph.cache.put(item)) }
            }
        }
    }
}
