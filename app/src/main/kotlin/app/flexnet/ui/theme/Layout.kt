package app.flexnet.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The layout the screen size calls for.
 * - [PHONE]: narrow screens. Top bar, bottom navigation bar, poster-style banner card, smaller cards.
 * - [TABLET]: portrait tablets. Top and bottom bars like a phone, with the wide banner.
 * - [WIDE]: TVs, landscape tablets and phones in landscape. Side rail and wide banner.
 */
enum class FormFactor { PHONE, TABLET, WIDE }

@Composable
fun formFactor(): FormFactor {
    val c = LocalConfiguration.current
    val w = c.screenWidthDp
    val h = c.screenHeightDp
    return when {
        w < 600 -> FormFactor.PHONE
        w < 900 && h > w -> FormFactor.TABLET
        else -> FormFactor.WIDE
    }
}

/** True when the app uses the top bar and bottom navigation instead of the side rail. */
@Composable
fun usesBottomNav(): Boolean = formFactor() != FormFactor.WIDE

/** Poster width for the user's poster size setting, a little smaller on phones. */
@Composable
fun posterWidth(): Dp {
    val base = LocalAppearance.current.posterSize.widthDp
    return (if (formFactor() == FormFactor.PHONE) base * 0.8f else base.toFloat()).dp
}

/** Horizontal page margin: tighter on phones. */
@Composable
fun pageMargin(): Dp = if (formFactor() == FormFactor.PHONE) 16.dp else 24.dp

/** Poster width for grids (Search, Library): three across on phones, else the normal poster width. */
@Composable
fun gridPosterWidth(): Dp {
    if (formFactor() != FormFactor.PHONE) return posterWidth()
    val screen = LocalConfiguration.current.screenWidthDp
    return ((screen - 2 * 16 - 2 * 10) / 3f).coerceAtLeast(90f).dp
}
