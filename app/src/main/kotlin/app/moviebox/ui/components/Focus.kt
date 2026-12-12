package app.moviebox.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.moviebox.ui.theme.LocalAppearance

/**
 * Clickable by touch, mouse and D-pad (OK / Enter). Shows a white frame and a small zoom
 * when focused, so it is always clear where the remote's focus is.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tvClickable(
    shape: Shape = RoundedCornerShape(10.dp),
    zoom: Float = 1.06f,
    onFocus: ((Boolean) -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val allowZoom = LocalAppearance.current.focusZoom
    val scale by animateFloatAsState(if (focused && allowZoom) zoom else 1f, label = "focusScale")
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .then(if (focused) Modifier.border(3.dp, Color.White, shape) else Modifier)
        .clip(shape)
        .onFocusChanged { focused = it.isFocused; onFocus?.invoke(it.isFocused) }
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
}
