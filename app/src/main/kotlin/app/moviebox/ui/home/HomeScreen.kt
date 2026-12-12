package app.moviebox.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.moviebox.LocalGraph
import app.moviebox.api.HomeSection
import app.moviebox.api.MediaItem
import app.moviebox.data.HistoryEntry
import app.moviebox.data.itemKey
import app.moviebox.ext.LoadedProvider
import app.moviebox.ui.components.AppButton
import app.moviebox.ui.components.ChoiceDialog
import app.moviebox.ui.components.MetaChip
import app.moviebox.ui.components.NetImage
import app.moviebox.ui.components.PosterRow
import app.moviebox.ui.components.RatingBadge
import app.moviebox.ui.components.SectionTitle
import app.moviebox.ui.components.WideCard
import app.moviebox.ui.components.tvClickable

/** The extension chosen for Home and Search, or the first one available. */
@Composable
fun selectedProvider(): LoadedProvider? {
    val graph = LocalGraph.current
    val providers by graph.extensions.providers.collectAsState()
    val data by graph.profiles.data.collectAsState()
    return providers.firstOrNull { it.provider.id == data.settings.selectedProviderId } ?: providers.firstOrNull()
}

@Composable
fun ProviderPicker(current: LoadedProvider?, modifier: Modifier = Modifier, onManage: () -> Unit) {
    val graph = LocalGraph.current
    val providers by graph.extensions.providers.collectAsState()
    var open by remember { mutableStateOf(false) }
    Row(
        modifier
            .tvClickable(RoundedCornerShape(50)) { if (providers.isEmpty()) onManage() else open = true }
            .background(Color(0xCC24242B))
            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Extension, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(current?.provider?.name ?: "No extension", color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        Icon(Icons.Filled.ArrowDropDown, null, tint = Color.White)
    }
    if (open) {
        ChoiceDialog(
            title = "Choose extension",
            options = providers,
            selected = current,
            label = { it.provider.name },
            subtitle = { it.extension.kind.name.lowercase().replaceFirstChar(Char::uppercase) },
            onDismiss = { open = false },
        ) { p ->
            graph.profiles.updateSettings { it.copy(selectedProviderId = p.provider.id) }
            open = false
        }
    }
}

fun remaining(e: HistoryEntry): String {
    val prefix = if (e.season != null && e.episode != null) "S${e.season}E${e.episode} · " else ""
    if (e.upNext) return prefix + (e.episodeTitle ?: "Next episode")
    val mins = ((e.durationMs - e.positionMs) / 60000).coerceAtLeast(1)
    return "$prefix$mins min left"
}

@Composable
fun HomeScreen(
    openDetails: (String) -> Unit,
    play: (String, String?) -> Unit,
    openExtensions: () -> Unit,
) {
    val graph = LocalGraph.current
    val data by graph.profiles.data.collectAsState()
    val loadingExt by graph.extensions.loading.collectAsState()
    val current = selectedProvider()
    var sections by remember { mutableStateOf<List<HomeSection>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(current?.provider?.id, reloadTick, loadingExt) {
        val p = current?.provider
        if (p == null) { sections = emptyList(); loading = loadingExt; return@LaunchedEffect }
        loading = true; error = null
        runCatching { p.home() }
            .onSuccess { list ->
                sections = list.map { s -> s.copy(items = s.items.map { it.copy(providerId = p.id) }) }.filter { it.items.isNotEmpty() }
                sections.forEach { s -> s.items.forEach(graph.cache::put) }
            }
            .onFailure { error = it.message ?: "Could not load ${p.name}" }
        loading = false
    }

    val continueWatching = data.history.filter { !it.upNext && !it.finished }
    val upNext = data.history.filter { it.upNext }
    val hero = sections.firstOrNull()?.items?.firstOrNull { it.backdrop != null } ?: sections.firstOrNull()?.items?.firstOrNull()
    val open = { item: MediaItem -> openDetails(graph.cache.put(item)) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        item(key = "top") {
            if (hero != null && data.settings.showHero) {
                Hero(hero, current, onPlay = {
                    val key = graph.cache.put(hero)
                    play(key, graph.profiles.history(hero)?.episodeId)
                }, onInfo = { open(hero) }, onManage = openExtensions)
            } else {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Home", color = Color.White, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    ProviderPicker(current, onManage = openExtensions)
                }
            }
        }
        if (continueWatching.isNotEmpty()) {
            item(key = "continue") {
                WideRow("Continue Watching", continueWatching, graph, play, onRemove = { graph.profiles.removeFromHistory(it.item) })
            }
        }
        if (upNext.isNotEmpty()) {
            item(key = "upnext") { WideRow("Up next", upNext, graph, play, onRemove = { graph.profiles.removeFromHistory(it.item) }) }
        }
        if (data.myList.isNotEmpty()) {
            item(key = "mylist") { PosterRow("My List", data.myList) { open(it) } }
        }
        when {
            loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            current == null -> item(key = "empty") {
                Message("No extensions enabled", "Add or enable an extension to fill the home page.", "Open Extensions", openExtensions)
            }
            error != null -> item(key = "error") {
                Message("Couldn't load ${current.provider.name}", error!!, "Retry") { reloadTick++ }
            }
            else -> items(sections, key = { "s_" + it.title }) { s -> PosterRow(s.title, s.items) { open(it) } }
        }
    }
}

@Composable
private fun WideRow(
    title: String,
    entries: List<HistoryEntry>,
    graph: app.moviebox.AppGraph,
    play: (String, String?) -> Unit,
    onRemove: (HistoryEntry) -> Unit,
) {
    Column(Modifier.padding(vertical = 10.dp)) {
        SectionTitle(title)
        Spacer(Modifier.height(10.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(entries, key = { it.key }) { e ->
                WideCard(
                    title = e.item.title,
                    subtitle = remaining(e),
                    image = e.thumbnail ?: e.item.backdrop ?: e.item.poster,
                    progress = if (e.upNext) null else e.progress,
                    onLongClick = { onRemove(e) },
                ) { play(graph.cache.put(e.item), e.episodeId) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(item: MediaItem, current: LoadedProvider?, onPlay: () -> Unit, onInfo: () -> Unit, onManage: () -> Unit) {
    val graph = LocalGraph.current
    val data by graph.profiles.data.collectAsState()
    val inList = data.myList.any { itemKey(it) == itemKey(item) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
        val h = (maxWidth * 0.5f).coerceIn(340.dp, 560.dp).coerceAtMost(maxOf(screenH * 0.72f, 340.dp))
        Box(Modifier.fillMaxWidth().height(h)) {
            NetImage(item.backdrop ?: item.poster, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholderIcon = false)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xE6000000), 0.6f to Color(0x33000000), 1f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to MaterialTheme.colorScheme.background)))
            ProviderPicker(current, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(20.dp), onManage = onManage)
            Column(
                Modifier.align(Alignment.BottomStart).padding(start = 32.dp, end = 32.dp, bottom = 24.dp).widthIn(max = 640.dp),
            ) {
                Text(item.title, color = Color.White, style = MaterialTheme.typography.headlineLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.year?.let { MetaChip(it.toString()) }
                    MetaChip(item.type.name.lowercase().replaceFirstChar(Char::uppercase), outlined = true)
                    item.rating?.let { if (it > 0) RatingBadge(it) }
                    item.badge?.let { MetaChip(it, color = MaterialTheme.colorScheme.secondary) }
                }
                Spacer(Modifier.height(18.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppButton("Play", Icons.Filled.PlayArrow, primary = true, onClick = onPlay)
                    AppButton(if (inList) "My List" else "My List", if (inList) Icons.Filled.Check else Icons.Filled.Add) { graph.profiles.toggleMyList(item) }
                    AppButton("More Info", Icons.Filled.Info, onClick = onInfo)
                }
            }
        }
    }
}

@Composable
fun Message(title: String, text: String, action: String?, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(text, color = Color(0xFFA8A8B0), style = MaterialTheme.typography.bodyLarge)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            AppButton(action, Icons.Filled.Refresh, onClick = onAction)
        }
    }
}
