package app.moviebox.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.moviebox.api.Episode
import app.moviebox.api.MediaDetails
import app.moviebox.ui.components.NetImage
import app.moviebox.ui.components.SelectChip
import app.moviebox.ui.components.tvClickable

/**
 * Side panel listing episodes with thumbnails, runtime, overview and progress.
 * Opens on the current season with focus on the episode that is playing.
 */
@Composable
fun EpisodesPanel(
    details: MediaDetails,
    current: Episode?,
    progress: Map<String, Float>,
    onClose: () -> Unit,
    onPick: (Episode) -> Unit,
) {
    val seasons = remember(details) { details.seasons.sortedBy { it.number } }
    var seasonIndex by remember(details) {
        mutableIntStateOf(seasons.indexOfFirst { it.number == current?.season }.coerceAtLeast(0))
    }
    val episodes = seasons.getOrNull(seasonIndex)?.episodes?.sortedBy { it.number }.orEmpty()
    val startIndex = episodes.indexOfFirst { it.id == current?.id }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (startIndex - 1).coerceAtLeast(0))
    val focus = remember { FocusRequester() }
    LaunchedEffect(seasonIndex) { runCatching { focus.requestFocus() } }

    val screenW = LocalConfiguration.current.screenWidthDp
    val panelWidth = (screenW * 0.5f).coerceIn(320f, 520f).dp
    val accent = MaterialTheme.colorScheme.primary

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x88000000))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(panelWidth)
                .background(Brush.horizontalGradient(listOf(Color(0xF2141418), Color(0xFA0E0E11))))
                .pointerInput(Unit) { detectTapGestures { } } // taps inside the panel don't close it
                .padding(top = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Episodes", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(details.item.title, color = Color(0xFFA8A8B0), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(44.dp).tvClickable(RoundedCornerShape(22.dp), onClick = onClose).background(Color(0x33FFFFFF)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Close, "Close", tint = Color.White) }
            }
            if (seasons.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(seasons.size) { i ->
                        SelectChip(seasons[i].title ?: "Season ${seasons[i].number}", i == seasonIndex) { seasonIndex = i }
                    }
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(episodes, key = { it.id }) { ep ->
                    val isCurrent = ep.id == current?.id
                    val p = progress[ep.id] ?: 0f
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (ep.id == episodes.getOrNull(startIndex)?.id) Modifier.focusRequester(focus) else Modifier)
                            .tvClickable(RoundedCornerShape(12.dp), zoom = 1.02f) { onPick(ep) }
                            .background(if (isCurrent) accent.copy(alpha = 0.18f) else Color(0x14FFFFFF))
                            .then(if (isCurrent) Modifier.border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp)) else Modifier)
                            .padding(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(Modifier.width(150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))) {
                            NetImage(ep.thumbnail, Modifier.fillMaxSize())
                            Box(
                                Modifier.align(Alignment.Center).size(38.dp).clip(RoundedCornerShape(19.dp)).background(Color(0x99000000)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(if (isCurrent) Icons.Filled.Equalizer else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            if (p > 0f) {
                                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0f, 1f)).background(accent))
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "E${ep.number}" + (ep.runtimeMinutes?.let { " · ${it}m" } ?: ""),
                                    color = if (isCurrent) accent else Color(0xFFA8A8B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                when {
                                    isCurrent -> Text("Playing", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    p >= 0.95f -> Icon(Icons.Filled.CheckCircle, "Watched", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(ep.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            ep.overview?.let {
                                Spacer(Modifier.height(2.dp))
                                Text(it, color = Color(0xFFB0B0B8), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
