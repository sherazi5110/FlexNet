package app.flexnet.ui.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flexnet.api.Episode
import app.flexnet.api.SegmentType
import app.flexnet.api.SkipSegment
import app.flexnet.ui.components.NetImage
import app.flexnet.ui.components.tvClickable
import kotlinx.coroutines.delay

fun formatTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

/** Round icon button for the player. */
@Composable
fun PlayerIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Int = 52, onClick: () -> Unit) {
    Box(
        modifier.size(size.dp).tvClickable(CircleShape, zoom = 1.1f, onClick = onClick).background(Color(0x33000000)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size((size * 0.6f).dp)) }
}

/** Text button in the player's top / bottom bars, e.g. "Subtitles Off" or "1080p". */
@Composable
fun PlayerTextButton(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.tvClickable(RoundedCornerShape(8.dp), zoom = 1.05f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = Color.White, fontSize = 15.sp, maxLines = 1, softWrap = false)
    }
}

/**
 * Vertical slider (brightness / volume). Drag or tap anywhere on it; with a remote,
 * focus it and use Up / Down.
 */
@Composable
fun VerticalSlider(
    value: Float,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onInteract: () -> Unit,
    onChange: (Float) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val trackWidth by animateDpAsState(if (focused) 8.dp else 5.dp, label = "track")
    Column(
        modifier
            .width(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(if (focused) Color(0x66FFFFFF) else Color(0x44000000))
            .then(if (focused) Modifier.border(2.dp, Color.White, RoundedCornerShape(28.dp)) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionUp -> { onInteract(); onChange((value + 0.07f).coerceIn(0f, 1f)); true }
                    Key.DirectionDown -> { onInteract(); onChange((value - 0.07f).coerceIn(0f, 1f)); true }
                    else -> false
                }
            }
            .focusable()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        onInteract()
                        onChange((1f - down.position.y / size.height).coerceIn(0f, 1f))
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            onInteract()
                            onChange((1f - c.position.y / size.height).coerceIn(0f, 1f))
                        }
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.width(trackWidth).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Color(0x66FFFFFF)))
            Box(Modifier.width(trackWidth).fillMaxHeight(value.coerceIn(0f, 1f)).clip(RoundedCornerShape(4.dp)).background(accent))
        }
        Spacer(Modifier.height(10.dp))
        Text("${(value * 100).toInt()}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Horizontal seek bar. Touch: tap or drag. Remote: focus it and press Left / Right.
 * Skip segments are drawn as marks on the track.
 */
@Composable
fun SeekBar(
    position: Long,
    buffered: Long,
    duration: Long,
    scrub: Long?,
    segments: List<SkipSegment>,
    stepMs: Long,
    modifier: Modifier = Modifier,
    onInteract: () -> Unit,
    onScrub: (Long) -> Unit,
    onSeek: (Long) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val shown = scrub ?: position
    val fraction = if (duration > 0) (shown.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val bufferedFraction = if (duration > 0) (buffered.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val trackHeight by animateDpAsState(if (focused || scrub != null) 8.dp else 5.dp, label = "seek")
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier
            .height(36.dp)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || duration <= 0) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> { onInteract(); onSeek((position - stepMs).coerceAtLeast(0)); true }
                    Key.DirectionRight -> { onInteract(); onSeek((position + stepMs).coerceAtMost(duration)); true }
                    else -> false
                }
            }
            .focusable()
            .pointerInput(duration) {
                if (duration <= 0) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    onInteract()
                    fun at(x: Float) = ((x / size.width).coerceIn(0f, 1f) * duration).toLong()
                    var target = at(down.position.x)
                    onScrub(target)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        target = at(c.position.x)
                        onScrub(target)
                    }
                    onSeek(target)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val width = maxWidth
        Box(Modifier.fillMaxWidth().height(trackHeight).clip(RoundedCornerShape(4.dp)).background(Color(0x44FFFFFF))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(bufferedFraction).background(Color(0x77FFFFFF)))
            if (duration > 0) {
                segments.forEach { s ->
                    val start = (s.startMs.toFloat() / duration).coerceIn(0f, 1f)
                    val end = (s.endMs.toFloat() / duration).coerceIn(0f, 1f)
                    Box(
                        Modifier.offset(x = width * start).fillMaxHeight().width(width * (end - start))
                            .background(if (s.type == SegmentType.CREDITS) Color(0x66FFB300) else Color(0x6600E5FF)),
                    )
                }
            }
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(accent))
        }
        val thumb = if (focused || scrub != null) 20.dp else 14.dp
        Box(
            Modifier.offset(x = width * fraction - thumb / 2).size(thumb).clip(CircleShape).background(accent)
                .then(if (focused) Modifier.border(2.dp, Color.White, CircleShape) else Modifier),
        )
        if (scrub != null) {
            with(density) {
                Text(
                    formatTime(scrub), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.offset(x = (width * fraction - 24.dp).coerceAtLeast(0.dp), y = (-24).dp)
                        .clip(RoundedCornerShape(4.dp)).background(Color(0xCC000000)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/** "Skip Intro" / "Skip Recap" button (bottom right). */
@Composable
fun SkipButton(type: SegmentType, focus: FocusRequester, modifier: Modifier = Modifier, onSkip: () -> Unit) {
    val label = when (type) {
        SegmentType.INTRO -> "Skip Intro"
        SegmentType.RECAP -> "Skip Recap"
        SegmentType.PREVIEW -> "Skip Preview"
        SegmentType.CREDITS -> "Skip Credits"
    }
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .focusRequester(focus)
            .tvClickable(RoundedCornerShape(8.dp), zoom = 1.06f, onFocus = { focused = it }, onClick = onSkip)
            .background(if (focused) Color.White else Color(0xCC1E1E24))
            .border(2.dp, Color.White, RoundedCornerShape(8.dp))
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (focused) Color.Black else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, softWrap = false)
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Filled.PlayArrow, null, tint = if (focused) Color.Black else Color.White)
    }
}

/** Next episode card with an optional autoplay countdown. */
@Composable
fun NextUpCard(
    episode: Episode,
    countdownSeconds: Int?,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
    onPlay: () -> Unit,
    onCancel: () -> Unit,
) {
    var left by remember(episode.id) { mutableIntStateOf(countdownSeconds ?: 0) }
    // The countdown always plays the episode it is showing, even if the card is recomposed.
    val play by rememberUpdatedState(onPlay)
    if (countdownSeconds != null) {
        LaunchedEffect(episode.id) {
            while (left > 0) { delay(1000); left-- }
            play()
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier.widthIn(max = 380.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xEE141418)).padding(14.dp),
    ) {
        Text("Next episode", color = Color(0xFFA8A8B0), fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(120.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))) {
                NetImage(episode.thumbnail, Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("S${episode.season}:E${episode.number}", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(episode.title, color = Color.White, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            var f1 by remember { mutableStateOf(false) }
            Row(
                Modifier.focusRequester(focus)
                    .tvClickable(RoundedCornerShape(8.dp), onFocus = { f1 = it }, onClick = onPlay)
                    .background(Color.White).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.Black)
                Text(
                    if (countdownSeconds != null) "Play in $left" else "Play now",
                    color = Color.Black, fontWeight = FontWeight.Bold, softWrap = false,
                )
            }
            Box(
                Modifier.tvClickable(RoundedCornerShape(8.dp), onClick = onCancel).background(Color(0x553A3A44))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) { Text("Cancel", color = Color.White, softWrap = false) }
        }
    }
}

/** Centre-of-screen feedback for gestures (brightness, volume, seek, double tap). */
sealed interface Hud {
    data class Level(val icon: ImageVector, val value: Float) : Hud
    data class Seek(val target: Long, val delta: Long) : Hud
    data class Jump(val forward: Boolean, val seconds: Int) : Hud
}

@Composable
fun HudView(hud: Hud, modifier: Modifier = Modifier) {
    when (hud) {
        is Hud.Level -> Row(
            modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xCC000000)).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(hud.icon, null, tint = Color.White)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.width(140.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x55FFFFFF))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(hud.value.coerceIn(0f, 1f)).background(MaterialTheme.colorScheme.primary))
            }
            Spacer(Modifier.width(12.dp))
            Text("${(hud.value * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.Bold)
        }
        is Hud.Seek -> Column(
            modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xCC000000)).padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val sign = if (hud.delta >= 0) "+" else "-"
            Text("$sign${formatTime(kotlin.math.abs(hud.delta))}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(formatTime(hud.target), color = Color(0xFFD0D0D6), fontSize = 14.sp)
        }
        is Hud.Jump -> Text(
            (if (hud.forward) "+" else "-") + "${hud.seconds}s",
            color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
            modifier = modifier.clip(RoundedCornerShape(40.dp)).background(Color(0x99000000)).padding(horizontal = 26.dp, vertical = 16.dp),
        )
    }
}
