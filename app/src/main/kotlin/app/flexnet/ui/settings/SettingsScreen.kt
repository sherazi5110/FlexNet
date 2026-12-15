package app.flexnet.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.flexnet.LocalGraph
import app.flexnet.Routes
import app.flexnet.data.PosterSize
import app.flexnet.data.ResizeMode
import app.flexnet.data.SkipMode
import app.flexnet.ui.components.Avatar
import app.flexnet.ui.components.ConfirmDialog
import app.flexnet.ui.components.InputDialog
import app.flexnet.ui.components.SettingChoice
import app.flexnet.ui.components.SettingHeader
import app.flexnet.ui.components.SettingLink
import app.flexnet.ui.components.SettingToggle
import app.flexnet.ui.components.tvClickable
import app.flexnet.ui.theme.Accents

@Composable
fun SettingsPage(title: String, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 820.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .statusBarsPadding().padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
            content()
            Spacer(Modifier.height(48.dp))
        }
    }
}

@Composable
fun SettingsScreen(navigate: (String) -> Unit) {
    val graph = LocalGraph.current
    val profile by graph.profiles.current.collectAsState()
    val installed by graph.extensions.installed.collectAsState()
    val tidbKey by graph.theIntroDbKey.collectAsState()
    val data by graph.profiles.data.collectAsState()
    var editKey by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    SettingsPage("Settings") {
        SettingHeader("Profile")
        profile?.let { p ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(p, 56)
                Spacer(Modifier.width(16.dp))
                Text(p.name, color = Color.White, style = MaterialTheme.typography.titleLarge)
            }
            SettingLink("Edit profile", "Name, colour and avatar", Icons.Filled.Edit) { navigate(Routes.profileEdit(p.id)) }
        }
        SettingLink("Switch or manage profiles", null, Icons.Filled.SwitchAccount) { navigate(Routes.PROFILES) }

        SettingHeader("Extensions")
        SettingLink(
            "CloudStream extensions",
            "${installed.size} installed · repositories, install, update",
            Icons.Filled.Extension,
        ) { navigate(Routes.EXTENSIONS) }

        SettingHeader("General")
        SettingLink("Appearance", "Accent colour, poster size, home layout", Icons.Filled.Palette) { navigate(Routes.APPEARANCE) }
        SettingLink("Player & playback", "Gestures, skip intro, autoplay, quality, subtitles", Icons.Filled.PlayCircle) { navigate(Routes.PLAYBACK) }

        SettingHeader("Metadata")
        SettingToggle(
            "IMDb metadata",
            "Look titles up on IMDb for ratings, plot, cast and episode names. Also finds the ids Skip Intro needs.",
            data.settings.imdbMetadata,
        ) { v -> graph.profiles.updateSettings { it.copy(imdbMetadata = v) } }

        SettingHeader("Skip intro data")
        SettingLink(
            "TheIntroDB API key",
            if (tidbKey.isBlank()) "Optional. Works without a key at a lower rate limit." else "Key saved",
            Icons.Filled.Key,
        ) { editKey = true }
        Text(
            "Skip segments come from the extension first, then TheIntroDB (TMDB/IMDb ids), then AniSkip (MyAnimeList ids).",
            color = Color(0xFF8E8E96), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp),
        )

        SettingHeader("Data")
        SettingLink("Clear watch history", "For this profile only", Icons.Filled.DeleteSweep) { confirmClear = true }

        SettingHeader("About")
        Text("FlexNet 1.0.0", color = Color(0xFFA8A8B0), modifier = Modifier.padding(horizontal = 16.dp))
        Text(
            "Logo font: Graphique, from oNline Web Fonts (onlinewebfonts.com), licensed under CC BY 3.0.",
            color = Color(0xFF8E8E96), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp),
        )
    }

    if (editKey) {
        InputDialog("TheIntroDB API key", "Paste your key", tidbKey, "Save",
            message = "Get a free key at theintrodb.org for a higher rate limit. Leave empty to use it without a key.",
            onDismiss = { editKey = false }) { graph.setTheIntroDbKey(it); editKey = false }
    }
    if (confirmClear) {
        ConfirmDialog("Clear watch history?", "Continue Watching, Up next and episode progress will be cleared.", "Clear",
            onDismiss = { confirmClear = false }) { graph.profiles.clearHistory(); confirmClear = false }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen() {
    val graph = LocalGraph.current
    val data by graph.profiles.data.collectAsState()
    val s = data.settings
    fun set(t: (app.flexnet.data.ProfileSettings) -> app.flexnet.data.ProfileSettings) = graph.profiles.updateSettings(t)

    SettingsPage("Appearance") {
        SettingHeader("Accent colour")
        FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Accents.forEachIndexed { i, (name, c) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(46.dp).tvClickable(CircleShape) { set { it.copy(accentIndex = i) } }.background(c)
                            .then(if (i == s.accentIndex) Modifier.border(4.dp, Color.White, CircleShape) else Modifier),
                    )
                    Text(name, color = Color(0xFFA8A8B0), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        SettingHeader("Startup")
        val intro by graph.introEnabled.collectAsState()
        SettingToggle("Startup animation", "Play the FlexNet logo animation when the app opens", intro) { graph.setIntroEnabled(it) }

        SettingHeader("Theme")
        SettingToggle("AMOLED black", "Pure black background", s.amoledBlack) { v -> set { it.copy(amoledBlack = v) } }
        SettingToggle("Zoom focused items", "Cards grow slightly when selected with the remote", s.focusZoom) { v -> set { it.copy(focusZoom = v) } }

        SettingHeader("Home page")
        SettingToggle("Hero banner", "Large featured title at the top of Home", s.showHero) { v -> set { it.copy(showHero = v) } }
        SettingChoice("Poster size", PosterSize.entries, s.posterSize, { it.label }) { v -> set { it.copy(posterSize = v) } }
        SettingToggle("Show ratings on posters", null, s.showRatings) { v -> set { it.copy(showRatings = v) } }
        SettingToggle("Show titles under posters", null, s.showTitles) { v -> set { it.copy(showTitles = v) } }
    }
}

@Composable
fun PlaybackSettingsScreen() {
    val graph = LocalGraph.current
    val data by graph.profiles.data.collectAsState()
    val s = data.settings
    fun set(t: (app.flexnet.data.ProfileSettings) -> app.flexnet.data.ProfileSettings) = graph.profiles.updateSettings(t)

    SettingsPage("Player & playback") {
        SettingHeader("Episodes")
        SettingToggle("Autoplay next episode", "Starts the next episode after a countdown", s.autoplayNext) { v -> set { it.copy(autoplayNext = v) } }
        SettingChoice("Autoplay countdown", listOf(5, 10, 15, 20), s.autoplayCountdown, { "$it s" }) { v -> set { it.copy(autoplayCountdown = v) } }
        SettingToggle("Show \"Next episode\" during credits", "When credit timestamps are known", s.nextOnCredits) { v -> set { it.copy(nextOnCredits = v) } }

        SettingHeader("Skip")
        SettingChoice("Skip intro", SkipMode.entries, s.skipIntro, { it.label }) { v -> set { it.copy(skipIntro = v) } }
        SettingChoice("Skip recap", SkipMode.entries, s.skipRecap, { it.label }) { v -> set { it.copy(skipRecap = v) } }

        SettingHeader("Controls")
        SettingChoice("Seek step (buttons, double tap, remote)", listOf(5, 10, 15, 30), s.seekStepSeconds, { "$it s" }) { v -> set { it.copy(seekStepSeconds = v) } }
        SettingToggle("Double tap to seek", "Double tap left / right side of the video", s.doubleTapSeek) { v -> set { it.copy(doubleTapSeek = v) } }
        SettingToggle("Swipe gestures", "Left side: brightness · right side: volume · sideways: seek", s.swipeGestures) { v -> set { it.copy(swipeGestures = v) } }
        SettingToggle("Brightness & volume sliders", "Show the sliders on the sides of the player", s.showSideSliders) { v -> set { it.copy(showSideSliders = v) } }
        SettingToggle("Remember brightness", "Keep the player brightness between videos", s.rememberBrightness) { v -> set { it.copy(rememberBrightness = v) } }
        SettingChoice("Video size", ResizeMode.entries, s.resizeMode, { it.label }) { v -> set { it.copy(resizeMode = v) } }

        SettingHeader("Quality & language")
        SettingChoice("Maximum quality", listOf(0, 2160, 1080, 720, 480, 360), s.maxQuality, { if (it == 0) "Auto" else "${it}p" }) { v -> set { it.copy(maxQuality = v) } }
        SettingChoice("Playback speed", listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f), s.playbackSpeed, { "${it}x" }) { v -> set { it.copy(playbackSpeed = v) } }
        SettingChoice("Preferred audio language", Languages, s.audioLanguage, { languageName(it, "Default") }) { v -> set { it.copy(audioLanguage = v) } }
        SettingChoice("Preferred subtitle language", Languages, s.subtitleLanguage, { languageName(it, "Off") }) { v -> set { it.copy(subtitleLanguage = v) } }
        SettingChoice("Subtitle size", listOf(0.75f, 1f, 1.25f, 1.5f, 2f), s.subtitleScale, { "${(it * 100).toInt()}%" }) { v -> set { it.copy(subtitleScale = v) } }
    }
}

val Languages = listOf("", "en", "hi", "ur", "ja", "ko", "es", "fr", "de", "it", "pt", "ar", "tr", "ta", "te", "zh", "ru")

fun languageName(code: String, empty: String): String =
    if (code.isEmpty()) empty else java.util.Locale(code).getDisplayLanguage(java.util.Locale.ENGLISH).ifEmpty { code }
