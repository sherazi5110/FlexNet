package app.flexnet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.flexnet.data.itemKey
import app.flexnet.ui.details.DetailsScreen
import app.flexnet.ui.home.HomeScreen
import app.flexnet.ui.player.PlayerScreen
import app.flexnet.ui.profiles.ProfileEditScreen
import app.flexnet.ui.profiles.ProfilesScreen
import app.flexnet.ui.search.SearchScreen
import app.flexnet.ui.settings.AppearanceScreen
import app.flexnet.ui.settings.ExtensionsScreen
import app.flexnet.ui.settings.PlaybackSettingsScreen
import app.flexnet.ui.settings.SettingsScreen
import app.flexnet.ui.theme.FlexNetTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the main screens to build/outputs/roborazzi for visual review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var graph: AppGraph

    @Before
    fun setUp() {
        graph = (ApplicationProvider.getApplicationContext<FlexNetApp>()).graph
        // No network lookups while rendering.
        graph.profiles.updateSettings { it.copy(imdbMetadata = false) }
        if (graph.extensions.extraApis.isEmpty()) graph.extensions.extraApis += FakeSite()
        runBlocking { graph.extensions.reload() }
        // Some history so Continue Watching / Up next have content.
        runBlocking {
            val p = graph.extensions.provider(PROVIDER)!!
            val items = p.home().flatMap { it.items }.distinctBy { it.id }
            items.forEach(graph.cache::put)
            val shorts = items.first { it.id.endsWith("/shorts") }
            val d = p.details(shorts)
            episode2 = d.allEpisodes()[1].id
            graph.profiles.saveProgress(items.first { it.id.endsWith("/bbb") }, null, 240_000, 596_000)
            graph.profiles.saveProgress(shorts, d.allEpisodes()[1], 300_000, 888_000)
            graph.profiles.toggleMyList(shorts)
        }
    }

    private companion object { const val PROVIDER = "cs3:Fake Site" }

    @Composable
    private fun Shell(rail: Boolean = true, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalGraph provides graph) {
            FlexNetTheme(graph.profiles.data.value.settings) {
                Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    Box(Modifier.fillMaxSize()) { content() }
                }
            }
        }
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { Shell(content = content) }
        rule.waitForIdle()
        Thread.sleep(300)
        rule.mainClock.advanceTimeBy(1000)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private val shortsKey get() = itemKey(graph.cache.item("$PROVIDER::https://fake.example/series/shorts")!!)
    private var episode2 = ""

    @Test fun home() = shot("01_home") { HomeScreen({}, { _, _ -> }, {}) }

    @Test fun details() = shot("02_details_series") { DetailsScreen(shortsKey, { _, _ -> }, {}) }

    @Test fun search() = shot("03_search") { SearchScreen({}, {}) }

    @Test fun profiles() = shot("04_profiles") { ProfilesScreen({}, {}) }

    @Test fun profileEdit() = shot("05_profile_edit") { ProfileEditScreen(graph.profiles.current.value!!.id) {} }

    @Test fun settings() = shot("06_settings") { SettingsScreen {} }

    @Test fun appearance() = shot("07_appearance") { AppearanceScreen() }

    @Test fun playback() = shot("08_playback_settings") { PlaybackSettingsScreen() }

    @Test fun extensions() = shot("09_extensions") { ExtensionsScreen() }

    @Test fun player() = shot("10_player") { PlayerScreen(shortsKey, episode2) {} }

    @Test fun episodesPanel() {
        val d = runBlocking { graph.cache.details(shortsKey) }
        shot("14_episodes_panel") {
            app.flexnet.ui.player.EpisodesPanel(d, d.allEpisodes()[0], mapOf(d.allEpisodes()[0].id to 0.4f, episode2 to 1f), {}) {}
        }
    }

    @Config(qualifiers = "w400dp-h860dp-port-xxhdpi")
    @Test fun homePhone() = shot("11_home_phone") { HomeScreen({}, { _, _ -> }, {}) }

    @Config(qualifiers = "w400dp-h860dp-port-xxhdpi")
    @Test fun detailsPhone() = shot("12_details_phone") { DetailsScreen(shortsKey, { _, _ -> }, {}) }

    /** The whole app as it opens on a phone after picking a profile: top bar, banner card, bottom bar. */
    @Config(qualifiers = "w400dp-h860dp-port-xxhdpi")
    @Test fun appPhone() {
        graph.profilePickedThisSession = true
        graph.introPlayedThisSession = true
        shot("16_app_phone") { AppRoot() }
    }

    @Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
    @Test fun appTablet() {
        graph.profilePickedThisSession = true
        graph.introPlayedThisSession = true
        shot("17_app_tablet") { AppRoot() }
    }

    @Config(qualifiers = "w400dp-h860dp-port-xxhdpi")
    @Test fun libraryPhone() = shot("18_library_phone") { app.flexnet.ui.home.LibraryScreen({}, { _, _ -> }) }

    @Config(qualifiers = "w400dp-h860dp-port-xxhdpi")
    @Test fun settingsPhone() = shot("19_settings_phone") { SettingsScreen {} }

    @Config(qualifiers = "w800dp-h360dp-land-xxhdpi")
    @Test fun playerPhone() = shot("13_player_phone") { PlayerScreen(shortsKey, episode2) {} }

    /** Frames of the startup animation at key moments. */
    @Test fun intro() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shell { app.flexnet.ui.intro.IntroScreen {} } }
        var at = 0L
        for (ms in listOf(350L, 650L, 1500L, 2250L, 2500L, 2800L, 3250L, 3700L)) {
            rule.mainClock.advanceTimeBy(ms - at)
            at = ms
            rule.onRoot().captureRoboImage("build/outputs/roborazzi/intro_%04d.png".format(ms))
        }
    }

    /** Launcher icon, Android TV banner and wordmark. */
    @Test fun logo() = shot("15_logo") {
        Row(
            Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF202024)),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            val icon = androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground)
            Box(
                Modifier.size(200.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(androidx.compose.ui.graphics.Color(0xFF0C0C0F)),
            ) { androidx.compose.foundation.Image(icon, null, Modifier.fillMaxSize()) }
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(R.drawable.banner), null, Modifier.size(320.dp, 180.dp),
            )
            app.flexnet.ui.theme.Wordmark(height = 80.dp)
        }
    }
}
