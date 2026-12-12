package app.flexnet.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import app.flexnet.data.ProfileSettings

val Accents = listOf(
    "Red" to Color(0xFFE50914),
    "Crimson" to Color(0xFFE53935),
    "Orange" to Color(0xFFFF6D00),
    "Gold" to Color(0xFFFFB300),
    "Green" to Color(0xFF2ECC71),
    "Teal" to Color(0xFF00BFA5),
    "Blue" to Color(0xFF2979FF),
    "Purple" to Color(0xFF8E24AA),
    "Pink" to Color(0xFFEC407A),
)

val ProfileColors = listOf(
    Color(0xFFE50914), Color(0xFF2979FF), Color(0xFF2ECC71), Color(0xFFFFB300),
    Color(0xFF8E24AA), Color(0xFF00BFA5), Color(0xFFFF6D00), Color(0xFFEC407A),
)

val Rating = Color(0xFF00BCD4)
val Highlight = Color(0xFF46D369)

/** Appearance settings, readable anywhere in the UI. */
val LocalAppearance = staticCompositionLocalOf { ProfileSettings() }

@Composable
fun FlexNetTheme(settings: ProfileSettings, content: @Composable () -> Unit) {
    val accent = Accents.getOrElse(settings.accentIndex) { Accents[0] }.second
    val bg = if (settings.amoledBlack) Color.Black else Color(0xFF141418)
    val colors = darkColorScheme(
        primary = accent,
        onPrimary = Color.White,
        secondary = Highlight,
        background = bg,
        onBackground = Color.White,
        surface = if (settings.amoledBlack) Color(0xFF0A0A0A) else Color(0xFF1E1E24),
        onSurface = Color.White,
        surfaceVariant = Color(0xFF2A2A32),
        onSurfaceVariant = Color(0xFFB8B8C0),
        outline = Color(0xFF55555E),
    )
    val type = Typography(
        headlineLarge = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold),
        headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
        titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 16.sp),
        bodyMedium = TextStyle(fontSize = 14.sp),
        labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalAppearance provides settings) {
        MaterialTheme(colorScheme = colors, typography = type, content = content)
    }
}

/** The logo font (Graphique, res/font/graphique.ttf). Capitals only, with a built-in block shadow. */
val LogoFont = androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(app.flexnet.R.font.graphique))

/** The FlexNet wordmark: the logo font's glyphs, traced into res/drawable/logo_wordmark.xml. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 40.dp) {
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(app.flexnet.R.drawable.logo_wordmark),
        contentDescription = "FlexNet",
        modifier = modifier.height(height).aspectRatio(3f),
    )
}
