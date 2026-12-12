package app.flexnet.ui.details

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flexnet.LocalGraph
import app.flexnet.api.Episode
import app.flexnet.api.MediaDetails
import app.flexnet.data.itemKey
import app.flexnet.ui.components.AppButton
import app.flexnet.ui.components.IconAction
import app.flexnet.ui.components.MetaChip
import app.flexnet.ui.components.NetImage
import app.flexnet.ui.components.RatingBadge
import app.flexnet.ui.components.SelectChip
import app.flexnet.ui.components.tvClickable
import app.flexnet.ui.home.Message

@Composable
fun DetailsScreen(key: String, play: (String, String?) -> Unit, back: () -> Unit) {
    val graph = LocalGraph.current
    var details by remember { mutableStateOf<MediaDetails?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    BackHandler(onBack = back)

    LaunchedEffect(key, tick) {
        error = null
        runCatching { graph.cache.details(key) }.onSuccess { details = it }.onFailure { error = it.message ?: "Failed to load" }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val d = details
        when {
            d != null -> DetailsContent(d, key, play)
            error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Message("Couldn't load title", error!!, "Retry") { tick++ } }
            else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.primary)
        }
        IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.statusBarsPadding().padding(16.dp), onClick = back)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsContent(d: MediaDetails, key: String, play: (String, String?) -> Unit) {
    val graph = LocalGraph.current
    val data by graph.profiles.data.collectAsState()
    val item = d.item
    val history = data.history.firstOrNull { it.key == itemKey(item) }
    val inList = data.myList.any { itemKey(it) == itemKey(item) }
    val seasons = d.seasons.sortedBy { it.number }
    var seasonIndex by remember(d) {
        mutableIntStateOf(seasons.indexOfFirst { it.number == history?.season }.coerceAtLeast(0))
    }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(d) { runCatching { playFocus.requestFocus() } }

    val resumeEpisode: Episode? = d.allEpisodes().firstOrNull { it.id == history?.episodeId } ?: d.allEpisodes().firstOrNull()
    val playLabel = when {
        history != null && history.upNext && resumeEpisode != null -> "Play S${resumeEpisode.season}E${resumeEpisode.number}"
        history != null && !history.finished && history.positionMs > 0 ->
            if (resumeEpisode != null && d.isSeries) "Resume S${resumeEpisode.season}E${resumeEpisode.number}" else "Resume"
        else -> "Play"
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        // Backdrop fills the screen; scrims keep the text readable.
        NetImage(item.backdrop ?: item.poster, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholderIcon = false)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF0000000), 0.65f to Color(0x99000000), 1f to Color(0x55000000))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to MaterialTheme.colorScheme.background)))

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = if (wide) 48.dp else 20.dp, end = if (wide) 48.dp else 20.dp, top = if (wide) 72.dp else 200.dp, bottom = 48.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.Top) {
                    if (wide) {
                        NetImage(
                            item.poster ?: item.backdrop,
                            Modifier.width(210.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)),
                        )
                        Spacer(Modifier.width(32.dp))
                    }
                    Column(Modifier.weight(1f).widthIn(max = 760.dp)) {
                        Text(item.title, color = Color.White, style = MaterialTheme.typography.headlineLarge)
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            item.year?.let { MetaChip(it.toString()) }
                            d.ageRating?.let { MetaChip(it, outlined = true) }
                            if (d.isSeries) MetaChip("${seasons.size} Season${if (seasons.size == 1) "" else "s"}")
                            d.runtimeMinutes?.let { MetaChip("${it / 60}h ${it % 60}m".removePrefix("0h ")) }
                            d.imdbRating?.let { ImdbBadge(it) }
                            item.rating?.let { if (it > 0 && it != d.imdbRating) RatingBadge(it) }
                        }
                        if (d.languages.isNotEmpty() || d.genres.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                d.languages.forEach { Text(it, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge) }
                                d.genres.forEach { Text(it, color = Color(0xFFD0D0D6), style = MaterialTheme.typography.labelLarge) }
                            }
                        }
                        d.overview?.let {
                            Spacer(Modifier.height(14.dp))
                            Text(it, color = Color(0xFFE0E0E6), style = MaterialTheme.typography.bodyLarge)
                        }
                        Spacer(Modifier.height(20.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppButton(playLabel, Icons.Filled.PlayArrow, primary = true, modifier = Modifier.focusRequester(playFocus)) {
                                play(key, resumeEpisode?.id)
                            }
                            if (history != null && history.positionMs > 0 && !d.isSeries) {
                                AppButton("Start over", Icons.Filled.Replay) {
                                    graph.profiles.saveProgress(item, null, 0, history.durationMs)
                                    play(key, null)
                                }
                            }
                            AppButton("My List", if (inList) Icons.Filled.Check else Icons.Filled.Add) { graph.profiles.toggleMyList(item) }
                        }
                        if (d.cast.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Text("Cast: " + d.cast.joinToString(), color = Color(0xFFA8A8B0), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (seasons.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(28.dp))
                    Text("Episodes", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    if (seasons.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                            items(seasons.size) { i ->
                                SelectChip(seasons[i].title ?: "Season ${seasons[i].number}", i == seasonIndex) { seasonIndex = i }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
                val season = seasons.getOrNull(seasonIndex)
                items(season?.episodes?.sortedBy { it.number }.orEmpty(), key = { it.id }) { ep ->
                    EpisodeRow(ep, data.episodeProgress[ep.id], wide) { play(key, ep.id) }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(ep: Episode, progress: Float?, wide: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .tvClickable(RoundedCornerShape(12.dp), zoom = 1.015f, onClick = onClick)
            .background(Color(0x66141418))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(if (wide) 220.dp else 140.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))) {
            NetImage(ep.thumbnail, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center).size(40.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
            }
            if (progress != null && progress > 0f) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(accent))
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${ep.number}. ${ep.title}", color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                ep.runtimeMinutes?.let { Text("${it}m", color = Color(0xFFA8A8B0), style = MaterialTheme.typography.labelMedium) }
            }
            ep.overview?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = Color(0xFFB8B8C0), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** "IMDb 8.4" in IMDb's colours. */
@Composable
private fun ImdbBadge(rating: Double) {
    Row(
        Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xFFF5C518)).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("IMDb", color = Color.Black, style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Black)
        Spacer(Modifier.width(5.dp))
        Text(String.format(java.util.Locale.US, "%.1f", rating), color = Color.Black, style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    }
}
