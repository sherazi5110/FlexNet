package app.flexnet.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flexnet.LocalGraph
import app.flexnet.api.HomeSection
import app.flexnet.api.MediaItem
import app.flexnet.data.itemKey
import app.flexnet.ext.LoadedProvider
import app.flexnet.meta.MetadataService
import app.flexnet.ui.components.AppButton
import app.flexnet.ui.components.MetaChip
import app.flexnet.ui.components.NetImage
import app.flexnet.ui.components.PosterCard
import app.flexnet.ui.components.RatingBadge
import app.flexnet.ui.components.SectionTitle
import app.flexnet.ui.components.rememberLandscape
import app.flexnet.ui.components.tvClickable
import app.flexnet.ui.theme.LocalAppearance
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Top 10

private val TOP_10 = Regex("(?i)\\btop\\s*-?\\s*(10|ten)\\b")

/** Rows such as "Top 10 Movies Today" get the ranked layout with big numbers. */
fun isTop10(title: String): Boolean = TOP_10.containsMatchIn(title)

/** A Top 10 row: each poster has its rank drawn large behind its left side. */
@Composable
fun Top10Row(title: String, items: List<MediaItem>, onClick: (MediaItem) -> Unit) {
    val w = app.flexnet.ui.theme.posterWidth()
    Column(Modifier.padding(vertical = 10.dp)) {
        SectionTitle(title)
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = app.flexnet.ui.theme.pageMargin(), vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(items.take(10), key = { _, it -> it.providerId + it.id }) { i, item ->
                RankedPoster(i + 1, item, w) { onClick(item) }
            }
        }
    }
}

@Composable
private fun RankedPoster(rank: Int, item: MediaItem, posterWidth: Dp, onClick: () -> Unit) {
    val posterHeight = posterWidth * 1.5f
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // Digits are about 0.72 em tall: size them to fill ~95% of the poster height.
    val style = TextStyle(
        fontSize = with(density) { (posterHeight * 1.32f).toSp() },
        fontWeight = FontWeight.Black,
        letterSpacing = with(density) { (-posterHeight * 0.08f).toSp() },
    )
    val layout = remember(rank, style) { measurer.measure(rank.toString(), style) }
    val numberWidth = with(density) { layout.size.width.toDp() }
    // The poster covers the right part of the number, as on Netflix.
    val overlap = numberWidth * 0.3f
    val stroke = with(density) { 2.5.dp.toPx() }
    val outline = Color(0xFF8A8A92)
    val fill = MaterialTheme.colorScheme.background
    Box(Modifier.width(numberWidth - overlap + posterWidth).height(posterHeight)) {
        Canvas(Modifier.width(numberWidth).fillMaxHeight()) {
            // Baseline on the poster's bottom edge.
            val topLeft = Offset(0f, size.height - layout.firstBaseline)
            drawText(layout, color = fill, topLeft = topLeft)
            drawText(layout, color = outline, topLeft = topLeft, drawStyle = Stroke(width = stroke))
        }
        PosterCard(item, Modifier.align(Alignment.CenterEnd), width = posterWidth.value.toInt(), showTitle = false, onClick = onClick)
    }
}

// ---------------------------------------------------------------- Banner carousel

private val TRENDING = Regex("(?i)trending")
private val POPULAR = Regex("(?i)popular|\\btop\\b|featured|\\bhot\\b")

/** Titles for the Home banner: every trending row (movies and series), else popular / top rows, else the first row. */
fun bannerItems(sections: List<HomeSection>, max: Int = 15): List<MediaItem> {
    val rows = sections.filter { TRENDING.containsMatchIn(it.title) }
        .ifEmpty { sections.filter { POPULAR.containsMatchIn(it.title) } }
        .ifEmpty { sections.take(1) }
    // Alternate between the rows so trending movies and trending series both show early.
    val longest = rows.maxOfOrNull { it.items.size } ?: 0
    val interleaved = (0 until longest).flatMap { i -> rows.mapNotNull { it.items.getOrNull(i) } }
    return interleaved.distinctBy { it.title.trim().lowercase() }.take(max)
}

private const val SLIDE_MS = 7000L

/** Big banners that slide automatically every few seconds; swipe to change, dots show the position. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroCarousel(
    items: List<MediaItem>,
    current: LoadedProvider?,
    onPlay: (MediaItem) -> Unit,
    onInfo: (MediaItem) -> Unit,
    onManage: () -> Unit,
    /** Phone layout: a tall poster card instead of the wide banner. */
    compact: Boolean = false,
    /** The wide banner carries the extension picker unless the top bar already has it. */
    showPicker: Boolean = true,
) {
    val graph = LocalGraph.current
    val data by graph.profiles.data.collectAsState()
    var index by remember(items) { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    val count = items.size
    val item = items[index.coerceIn(0, count - 1)]
    fun go(delta: Int) { index = ((index + delta) % count + count) % count }

    // Restarts after every change, so a swipe gets a full interval too.
    LaunchedEffect(index, count, dragging) {
        if (count > 1 && !dragging) {
            delay(SLIDE_MS)
            go(1)
        }
    }

    val inList = data.myList.any { itemKey(it) == itemKey(item) }
    if (compact) {
        PhoneBanner(
            item, index, count, inList, data.settings.imdbMetadata,
            onDrag = { dragging = it }, onSwipe = { go(it) },
            onPlay = { onPlay(item) }, onInfo = { onInfo(item) }, onToggleList = { graph.profiles.toggleMyList(item) },
        )
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val screenH = LocalConfiguration.current.screenHeightDp.dp
        val h = (maxWidth * 0.5f).coerceIn(360.dp, 580.dp).coerceAtMost(maxOf(screenH * 0.75f, 360.dp))
        val wide = maxWidth > 700.dp
        var dragged by remember { mutableFloatStateOf(0f) }
        Box(
            Modifier
                .fillMaxWidth()
                .height(h)
                .pointerInput(count) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true; dragged = 0f },
                        onDragEnd = {
                            dragging = false
                            val limit = 48.dp.toPx()
                            if (dragged < -limit) go(1) else if (dragged > limit) go(-1)
                        },
                        onDragCancel = { dragging = false },
                    ) { _, amount -> dragged += amount }
                },
        ) {
            Crossfade(item, animationSpec = tween(700), label = "banner") { shown ->
                BannerSlide(shown, wide, data.settings.imdbMetadata)
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xE6000000), 0.6f to Color(0x33000000), 1f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to MaterialTheme.colorScheme.background)))
            if (showPicker) ProviderPicker(current, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(20.dp), onManage = onManage)

            Column(Modifier.align(Alignment.BottomStart).padding(start = 32.dp, end = 32.dp, bottom = 24.dp).widthIn(max = 640.dp)) {
                // Only text and images change from slide to slide; the buttons stay put, so D-pad focus is kept.
                Crossfade(item, animationSpec = tween(500), label = "bannerText") { shown ->
                    Column {
                        BannerTitle(shown, data.settings.imdbMetadata)
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            shown.year?.let { MetaChip(it.toString()) }
                            MetaChip(shown.type.name.lowercase().replaceFirstChar(Char::uppercase), outlined = true)
                            shown.rating?.let { if (it > 0) RatingBadge(it) }
                            shown.badge?.let { MetaChip(it, color = MaterialTheme.colorScheme.secondary) }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppButton("Play", Icons.Filled.PlayArrow, primary = true) { onPlay(item) }
                    AppButton("My List", if (inList) Icons.Filled.Check else Icons.Filled.Add) { graph.profiles.toggleMyList(item) }
                    AppButton("More Info", Icons.Filled.Info) { onInfo(item) }
                }
            }
            if (count > 1) {
                Dots(count, index, Modifier.align(Alignment.BottomEnd).padding(end = 32.dp, bottom = 34.dp))
            }
        }
    }
}

/** Cinemeta artwork for [item], when metadata lookups are on and the extension gave no backdrop. */
@Composable
private fun rememberArtwork(item: MediaItem, enabled: Boolean): MetadataService.Artwork? {
    val graph = LocalGraph.current
    var art by remember(item) { mutableStateOf<MetadataService.Artwork?>(null) }
    LaunchedEffect(item, enabled) {
        if (enabled) art = graph.metadata.artwork(item)
    }
    return art
}

@Composable
private fun BannerSlide(item: MediaItem, wide: Boolean, lookup: Boolean) {
    val art = rememberArtwork(item, lookup && item.backdrop == null)
    val posterIsWide = rememberLandscape(listOf(item))
    val background = item.backdrop ?: art?.backdrop ?: item.poster?.takeIf { posterIsWide }
    Box(Modifier.fillMaxSize()) {
        if (background != null) {
            NetImage(background, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholderIcon = false, headers = item.posterHeaders)
        } else {
            // Only a portrait poster: a blurred copy fills the banner and the poster itself sits on the right.
            NetImage(item.poster, Modifier.fillMaxSize().blur(28.dp), placeholderIcon = false, headers = item.posterHeaders)
            Box(Modifier.fillMaxSize().background(Color(0x66000000)))
            if (wide && item.poster != null) {
                NetImage(
                    item.poster,
                    Modifier.align(Alignment.CenterEnd).padding(end = 72.dp, top = 96.dp, bottom = 56.dp)
                        .fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)),
                    headers = item.posterHeaders,
                )
            }
        }
    }
}

@Composable
private fun BannerTitle(item: MediaItem, lookup: Boolean, centered: Boolean = false) {
    val art = rememberArtwork(item, lookup)
    val text: @Composable () -> Unit = {
        Text(
            item.title, color = Color.White,
            style = if (centered) MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineLarge,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = if (centered) TextAlign.Center else null,
        )
    }
    val logo = art?.logo
    if (logo == null) {
        text()
    } else {
        SubcomposeAsyncImage(
            model = logo,
            contentDescription = item.title,
            contentScale = ContentScale.Fit,
            alignment = if (centered) Alignment.Center else Alignment.CenterStart,
            modifier = Modifier.heightIn(max = if (centered) 80.dp else 110.dp).widthIn(max = if (centered) 280.dp else 380.dp),
            loading = { text() },
            error = { text() },
        )
    }
}

/** Phone banner: a tall poster card with the title and two full-width buttons, and dots below it. */
@Composable
private fun PhoneBanner(
    item: MediaItem,
    index: Int,
    count: Int,
    inList: Boolean,
    lookup: Boolean,
    onDrag: (Boolean) -> Unit,
    onSwipe: (Int) -> Unit,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    onToggleList: () -> Unit,
) {
    var dragged by remember { mutableFloatStateOf(0f) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(16.dp))
                .pointerInput(count) {
                    detectHorizontalDragGestures(
                        onDragStart = { onDrag(true); dragged = 0f },
                        onDragEnd = {
                            onDrag(false)
                            val limit = 48.dp.toPx()
                            if (dragged < -limit) onSwipe(1) else if (dragged > limit) onSwipe(-1)
                        },
                        onDragCancel = { onDrag(false) },
                    ) { _, amount -> dragged += amount }
                }
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onInfo),
        ) {
            Crossfade(item, animationSpec = tween(700), label = "phoneBanner") { shown ->
                NetImage(shown.poster ?: shown.backdrop, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, placeholderIcon = false, headers = shown.posterHeaders)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 0.7f to Color(0x99000000), 1f to Color(0xF20A0A0A))))
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Crossfade(item, animationSpec = tween(500), label = "phoneBannerText") { shown ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        BannerTitle(shown, lookup, centered = true)
                        val meta = listOfNotNull(
                            shown.year?.toString(),
                            shown.type.name.lowercase().replaceFirstChar(Char::uppercase),
                            shown.rating?.takeIf { it > 0 }?.let { "★ " + String.format("%.1f", it) },
                            shown.badge,
                        ).joinToString("  •  ")
                        Spacer(Modifier.height(6.dp))
                        Text(meta, color = Color(0xFFD0D0D6), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppButton("Play", Icons.Filled.PlayArrow, primary = true, modifier = Modifier.weight(1f), onClick = onPlay)
                    AppButton("My List", if (inList) Icons.Filled.Check else Icons.Filled.Add, modifier = Modifier.weight(1f), onClick = onToggleList)
                }
            }
        }
        if (count > 1) {
            Spacer(Modifier.height(10.dp))
            Dots(count, index)
        }
    }
}

@Composable
private fun Dots(count: Int, index: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val selected = i == index
            val dotW by animateDpAsState(if (selected) 22.dp else 8.dp, label = "dot")
            Box(
                Modifier.width(dotW).height(8.dp).clip(RoundedCornerShape(50))
                    .background(if (selected) Color.White else Color(0x80FFFFFF)),
            )
        }
    }
}
