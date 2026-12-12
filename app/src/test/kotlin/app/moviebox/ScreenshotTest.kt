package app.moviebox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.moviebox.data.itemKey
import app.moviebox.ui.details.DetailsScreen
import app.moviebox.ui.home.HomeScreen
import app.moviebox.ui.player.PlayerScreen
import app.moviebox.ui.profiles.ProfileEditScreen
import app.moviebox.ui.profiles.ProfilesScreen
import app.moviebox.ui.search.SearchScreen
import app.moviebox.ui.settings.AppearanceScreen
import app.moviebox.ui.settings.ExtensionsScreen
import app.moviebox.ui.settings.PlaybackSettingsScreen
import app.moviebox.ui.settings.SettingsScreen
import app.moviebox.ui.theme.MovieBoxTheme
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
        graph = (ApplicationProvider.getApplicationContext<MovieBoxApp>()).graph
        runBlocking { graph.extensions.reload() }
        // Some history so Continue Watching / Up next have content.
        runBlocking {
            val p = graph.extensions.provider("demo")!!
            val items = p.home().flatMap { it.items }.map { it.copy(providerId = "demo") }
            items.forEach(graph.cache::put)
            val shorts = items.first { it.id == "shorts" }
            val d = p.details(shorts)
            graph.profiles.saveProgress(items.first { it.id == "bbb" }, null, 240_000, 596_000)
            graph.profiles.saveProgress(shorts, d.allEpisodes()[1], 300_000, 888_000)
            graph.profiles.toggleMyList(items.first { it.id == "tos" })
        }
    }

    @Composable
    private fun Shell(rail: Boolean = true, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalGraph provides graph) {
            MovieBoxTheme(graph.profiles.data.value.settings) {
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

    private val shortsKey get() = itemKey(graph.cache.item("demo::shorts")!!)

    @Test fun home() = shot("01_home") { HomeScreen({}, { _, _ -> }, {}) }

    @Test fun details() = shot("02_details_series") { DetailsScreen(shortsKey, { _, _ -> }, {}) }

    @Test fun search() = shot("03_search") { SearchScreen({}, {}) }

    @Test fun profiles() = shot("04_profiles") { ProfilesScreen({}, {}) }

    @Test fun profileEdit() = shot("05_profile_edit") { ProfileEditScreen(graph.profiles.current.value!!.id) {} }

    @Test fun settings() = shot("06_settings") { SettingsScreen {} }

    @Test fun appearance() = shot("07_appearance") { AppearanceScreen() }

    @Test fun playback() = shot("08_playback_settings") { PlaybackSettingsScreen() }

    @Test fun extensions() = shot("09_extensions") { ExtensionsScreen() }

    @Test fun player() = shot("10_player") { PlayerScreen(shortsKey, "s1e2") {} }

    @Test fun episodesPanel() {
        val d = runBlocking { graph.cache.details(shortsKey) }
        shot("14_episodes_panel") {
            app.moviebox.ui.player.EpisodesPanel(d, d.allEpisodes()[0], mapOf("s1e1" to 0.4f, "s1e2" to 1f), {}) {}
        }
    }

    @Config(qualifiers = "w400dp-h860dp-port-xxhdpi")
    @Test fun homePhone() = shot("11_home_phone") { HomeScreen({}, { _, _ -> }, {}) }

    @Config(qualifiers = "w400dp-h860dp-port-xxhdpi")
    @Test fun detailsPhone() = shot("12_details_phone") { DetailsScreen(shortsKey, { _, _ -> }, {}) }

    @Config(qualifiers = "w800dp-h360dp-land-xxhdpi")
    @Test fun playerPhone() = shot("13_player_phone") { PlayerScreen(shortsKey, "s1e2") {} }
}
