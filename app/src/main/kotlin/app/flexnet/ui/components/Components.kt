package app.flexnet.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flexnet.api.MediaItem
import app.flexnet.data.Profile
import app.flexnet.ui.theme.LocalAppearance
import app.flexnet.ui.theme.ProfileColors
import app.flexnet.ui.theme.Rating
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ConcurrentHashMap

/** White "Play"-style button or a dark secondary one. Sizes itself to its full label. */
@Composable
fun AppButton(
    text: String,
    icon: ImageVector? = null,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val bg = when {
        primary -> Color.White
        focused -> Color.White
        else -> Color(0x993A3A44)
    }
    val fg = if (primary || focused) Color.Black else Color.White
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (focused && primary) Modifier.border(3.dp, accent, RoundedCornerShape(8.dp)) else Modifier)
            .tvClickable(RoundedCornerShape(8.dp), zoom = 1.04f, onFocus = { focused = it }, onClick = onClick)
            .background(bg)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}

@Composable
fun IconAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        modifier
            .size(48.dp)
            .tvClickable(CircleShape, onClick = onClick)
            .background(Color(0x55000000)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(26.dp)) }
}

/** Selectable chip, e.g. a season or an extension. */
@Composable
fun SelectChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .tvClickable(RoundedCornerShape(50), zoom = 1.05f, onClick = onClick)
            .background(if (selected) accent else Color(0xFF2A2A32))
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}

/** Small label chip used for metadata (year, age rating, language...). Never truncated. */
@Composable
fun MetaChip(text: String, outlined: Boolean = false, color: Color = Color.White) {
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .then(if (outlined) Modifier.border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(4.dp)) else Modifier.background(Color(0x553A3A44)))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) { Text(text, color = color, style = MaterialTheme.typography.labelMedium, softWrap = false) }
}

@Composable
fun RatingBadge(rating: Double, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0xCC0B1F24))
            .border(1.dp, Rating, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Star, null, tint = Rating, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(3.dp))
        Text(String.format("%.1f", rating), color = Rating, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun NetImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    placeholderIcon: Boolean = true,
    headers: Map<String, String> = emptyMap(),
) {
    val context = LocalContext.current
    val model: Any? = if (headers.isEmpty()) url else remember(url, headers) {
        ImageRequest.Builder(context).data(url).apply { headers.forEach { (k, v) -> addHeader(k, v) } }.build()
    }
    SubcomposeAsyncImage(
        model = model,
        contentDescription = null,
        contentScale = contentScale,
        alignment = alignment,
        modifier = modifier,
        error = { ImagePlaceholder(placeholderIcon) },
        loading = { Box(Modifier.fillMaxSize().background(Color(0xFF24242B))) },
    )
}

@Composable
private fun ImagePlaceholder(icon: Boolean) {
    Box(Modifier.fillMaxSize().background(Color(0xFF24242B)), contentAlignment = Alignment.Center) {
        if (icon) Icon(Icons.Filled.Movie, null, tint = Color(0xFF55555E), modifier = Modifier.size(36.dp))
    }
}

/** Poster card with rating, badge and title: portrait (2:3), or 16:9 when [landscape]. */
@Composable
fun PosterCard(
    item: MediaItem,
    modifier: Modifier = Modifier,
    width: Int? = null,
    landscape: Boolean = false,
    showTitle: Boolean = LocalAppearance.current.showTitles,
    onClick: () -> Unit,
) {
    val look = LocalAppearance.current
    val base = width?.dp ?: app.flexnet.ui.theme.posterWidth()
    val w = if (landscape) base * LANDSCAPE_WIDTH else base
    val accent = MaterialTheme.colorScheme.primary
    Column(modifier.width(w)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
                .tvClickable(RoundedCornerShape(10.dp), onClick = onClick),
        ) {
            NetImage(
                if (landscape) item.backdrop ?: item.poster else item.poster ?: item.backdrop,
                Modifier.fillMaxSize(),
                headers = item.posterHeaders,
            )
            val rating = item.rating
            if (look.showRatings && rating != null && rating > 0) {
                RatingBadge(rating, Modifier.align(Alignment.BottomStart).padding(6.dp))
            }
            item.badge?.let {
                Text(
                    it, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(accent).padding(vertical = 4.dp, horizontal = 4.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        if (showTitle) {
            Text(
                item.title, color = Color(0xFFE6E6EA), style = MaterialTheme.typography.bodyMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** 16:9 card for Continue Watching / Up next, with a progress bar. */
@Composable
fun WideCard(
    title: String,
    subtitle: String,
    image: String?,
    progress: Float?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .width(if (app.flexnet.ui.theme.formFactor() == app.flexnet.ui.theme.FormFactor.PHONE) 230.dp else 280.dp)
            .aspectRatio(16f / 9f)
            .tvClickable(RoundedCornerShape(10.dp), zoom = 1.05f, onLongClick = onLongClick, onClick = onClick),
    ) {
        NetImage(image, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xE6000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color(0xFFD0D0D6), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (progress != null) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0.02f, 1f)).background(accent))
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    val phone = app.flexnet.ui.theme.formFactor() == app.flexnet.ui.theme.FormFactor.PHONE
    Row(modifier.fillMaxWidth().padding(horizontal = app.flexnet.ui.theme.pageMargin()), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text, color = Color.White,
            style = if (phone) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        if (action != null && onAction != null) {
            Text(
                action, color = Color(0xFFD0D0D6), style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.tvClickable(RoundedCornerShape(6.dp), onClick = onAction).padding(8.dp),
            )
        }
    }
}

/** A landscape card is this many times as wide as a portrait poster of the same size setting. */
const val LANDSCAPE_WIDTH = 1.75f

/**
 * A row of posters. Cards are landscape when the extension marks the row as horizontal, or when most
 * of its images turn out to be wider than tall; otherwise portrait.
 */
@Composable
fun PosterRow(
    title: String,
    items: List<MediaItem>,
    horizontal: Boolean = false,
    onViewAll: (() -> Unit)? = null,
    onClick: (MediaItem) -> Unit,
) {
    val landscape = rememberLandscape(items, horizontal)
    Column(Modifier.padding(vertical = 10.dp)) {
        SectionTitle(title, action = if (onViewAll != null) "View all" else null, onAction = onViewAll)
        Spacer(Modifier.height(10.dp))
        val phone = app.flexnet.ui.theme.formFactor() == app.flexnet.ui.theme.FormFactor.PHONE
        LazyRow(
            contentPadding = PaddingValues(horizontal = app.flexnet.ui.theme.pageMargin(), vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(if (phone) 10.dp else 16.dp),
        ) {
            items(items, key = { it.providerId + it.id }) { item -> PosterCard(item, landscape = landscape) { onClick(item) } }
        }
    }
}

/** Row id (first image urls) → landscape, so a row keeps its shape when Home is reopened. */
private val orientationCache = ConcurrentHashMap<String, Boolean>()

/**
 * True when the row should use landscape cards: [declared] by the extension, or measured from the
 * first few images (most of them wider than tall). Until measured, the row is portrait.
 */
@Composable
fun rememberLandscape(items: List<MediaItem>, declared: Boolean = false): Boolean {
    if (declared) return true
    val sample = remember(items) { items.filter { it.poster != null }.take(6) }
    val key = remember(sample) { sample.joinToString("|") { it.poster!! } }
    val context = LocalContext.current
    var landscape by remember(key) { mutableStateOf(orientationCache[key] ?: false) }
    LaunchedEffect(key) {
        if (sample.isEmpty() || orientationCache.containsKey(key)) return@LaunchedEffect
        val ratios = coroutineScope {
            sample.map { item ->
                async {
                    val request = ImageRequest.Builder(context).data(item.poster).size(240)
                        .apply { item.posterHeaders.forEach { (k, v) -> addHeader(k, v) } }
                        .build()
                    (context.imageLoader.execute(request) as? SuccessResult)?.drawable
                        ?.takeIf { it.intrinsicWidth > 0 && it.intrinsicHeight > 0 }
                        ?.let { it.intrinsicWidth.toFloat() / it.intrinsicHeight }
                }
            }.awaitAll().filterNotNull()
        }
        if (ratios.isEmpty()) return@LaunchedEffect
        val wide = ratios.count { it > 1.1f } * 2 > ratios.size
        orientationCache[key] = wide
        landscape = wide
    }
    return landscape
}

@Composable
fun Avatar(profile: Profile, size: Int = 40, modifier: Modifier = Modifier) {
    val color = ProfileColors.getOrElse(profile.colorIndex) { ProfileColors[0] }
    Box(
        modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size / 6).dp))
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.6f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            profile.avatar.ifEmpty { profile.name.take(1).uppercase() },
            color = Color.White, fontSize = (size * 0.45f).sp, fontWeight = FontWeight.Bold,
        )
    }
}

// ---- Settings rows (work with touch and D-pad: OK toggles / cycles) ----

@Composable
fun SettingToggle(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .tvClickable(RoundedCornerShape(10.dp), zoom = 1.01f) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = Color(0xFFA0A0A8), style = MaterialTheme.typography.bodyMedium)
        }
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.White),
        )
    }
}

/** Shows the current value; OK / tap moves to the next option. */
@Composable
fun <T> SettingChoice(title: String, options: List<T>, selected: T, label: (T) -> String, subtitle: String? = null, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .tvClickable(RoundedCornerShape(10.dp), zoom = 1.01f) { open = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = Color(0xFFA0A0A8), style = MaterialTheme.typography.bodyMedium)
        }
        Text(label(selected), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color(0xFFA0A0A8))
    }
    if (open) {
        ChoiceDialog(title, options, selected, label, onDismiss = { open = false }) { onSelect(it); open = false }
    }
}

@Composable
fun SettingLink(title: String, subtitle: String? = null, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvClickable(RoundedCornerShape(10.dp), zoom = 1.01f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = Color(0xFFA0A0A8), style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color(0xFFA0A0A8))
    }
}

@Composable
fun SettingHeader(text: String) {
    Text(
        text.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 6.dp),
    )
}
