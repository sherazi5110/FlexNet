package app.flexnet

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import app.flexnet.ui.intro.IntroScreen
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.flexnet.ui.components.Avatar
import app.flexnet.ui.components.tvClickable
import app.flexnet.ui.details.DetailsScreen
import app.flexnet.ui.home.HomeScreen
import app.flexnet.ui.home.LibraryScreen
import app.flexnet.ui.player.PlayerScreen
import app.flexnet.ui.profiles.ProfileEditScreen
import app.flexnet.ui.profiles.ProfilesScreen
import app.flexnet.ui.search.SearchScreen
import app.flexnet.ui.settings.AppearanceScreen
import app.flexnet.ui.settings.ExtensionsScreen
import app.flexnet.ui.settings.PlaybackSettingsScreen
import app.flexnet.ui.settings.SettingsScreen
import app.flexnet.ui.theme.FlexNetTheme
import app.flexnet.ui.theme.usesBottomNav
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth

object Routes {
    const val PROFILES = "profiles"
    const val PROFILE_EDIT = "profile/{id}"
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val EXTENSIONS = "settings/extensions"
    const val SETTINGS = "settings"
    const val APPEARANCE = "settings/appearance"
    const val PLAYBACK = "settings/playback"
    const val DETAILS = "details/{key}"
    const val PLAYER = "player/{key}?ep={ep}"

    fun profileEdit(id: String) = "profile/${Uri.encode(id)}"
    fun details(key: String) = "details/${Uri.encode(key)}"
    fun player(key: String, episodeId: String?) =
        "player/${Uri.encode(key)}" + (episodeId?.let { "?ep=${Uri.encode(it)}" } ?: "")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.lagradost.cloudstream3.CommonActivity.activity = this
        val graph = (application as FlexNetApp).graph
        setContent {
            val data by graph.profiles.data.collectAsState()
            CompositionLocalProvider(LocalGraph provides graph) {
                FlexNetTheme(data.settings) { AppRoot() }
            }
        }
    }
}

@Composable
internal fun AppRoot() {
    val graph = LocalGraph.current
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val fullScreen = route == null || route == Routes.PLAYER || route == Routes.PROFILES || route == Routes.PROFILE_EDIT
    // Every launch: the logo animation, then "Who's watching?".
    val start = if (!graph.profilePickedThisSession) Routes.PROFILES else Routes.HOME
    var showIntro by remember { mutableStateOf(!graph.introPlayedThisSession && graph.introEnabled.value) }

    Box(Modifier.fillMaxSize()) {
    // Phones and portrait tablets get a bottom navigation bar; TVs and landscape screens the side rail.
    val bottomNav = !fullScreen && usesBottomNav()
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!fullScreen && !bottomNav) SideRail(nav, route)
        Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            NavHost(nav, startDestination = start) {
                composable(Routes.PROFILES) {
                    ProfilesScreen(
                        onPicked = {
                            graph.profilePickedThisSession = true
                            nav.navigate(Routes.HOME) { popUpTo(0) }
                        },
                        onEdit = { nav.navigate(Routes.profileEdit(it)) },
                    )
                }
                composable(Routes.PROFILE_EDIT) { e ->
                    ProfileEditScreen(e.arguments?.getString("id") ?: "new") { nav.popBackStack() }
                }
                composable(Routes.HOME) {
                    HomeScreen(
                        openDetails = { nav.navigate(Routes.details(it)) },
                        play = { key, ep -> nav.navigate(Routes.player(key, ep)) },
                        openExtensions = { nav.navigate(Routes.EXTENSIONS) },
                    )
                }
                composable(Routes.SEARCH) {
                    SearchScreen(openDetails = { nav.navigate(Routes.details(it)) }, openExtensions = { nav.navigate(Routes.EXTENSIONS) })
                }
                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        openDetails = { nav.navigate(Routes.details(it)) },
                        play = { key, ep -> nav.navigate(Routes.player(key, ep)) },
                    )
                }
                composable(Routes.EXTENSIONS) { ExtensionsScreen() }
                composable(Routes.SETTINGS) { SettingsScreen(navigate = { nav.navigate(it) }) }
                composable(Routes.APPEARANCE) { AppearanceScreen() }
                composable(Routes.PLAYBACK) { PlaybackSettingsScreen() }
                composable(Routes.DETAILS) { e ->
                    DetailsScreen(
                        key = e.arguments?.getString("key").orEmpty(),
                        play = { key, ep -> nav.navigate(Routes.player(key, ep)) },
                        back = { nav.popBackStack() },
                    )
                }
                composable(Routes.PLAYER) { e ->
                    PlayerScreen(
                        key = e.arguments?.getString("key").orEmpty(),
                        initialEpisodeId = e.arguments?.getString("ep"),
                        back = { nav.popBackStack() },
                    )
                }
            }
        }
        if (bottomNav) BottomBar(nav, route)
        }
    }
    // The intro sits on top and fades out to reveal "Who's watching?".
    AnimatedVisibility(showIntro, enter = EnterTransition.None, exit = fadeOut(tween(450))) {
        IntroScreen {
            graph.introPlayedThisSession = true
            showIntro = false
        }
    }
    }
}

/** Switches between the top-level pages, keeping each page's state. */
private fun goTab(nav: NavHostController, route: String?, r: String) {
    if (route == r) return
    nav.navigate(r) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Bottom navigation for phones and portrait tablets. */
@Composable
private fun BottomBar(nav: NavHostController, route: String?) {
    val graph = LocalGraph.current
    val profile by graph.profiles.current.collectAsState()
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xF20D0D0F))
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottomItem(Icons.Filled.Home, "Home", route == Routes.HOME) { goTab(nav, route, Routes.HOME) }
        BottomItem(Icons.Filled.Search, "Search", route == Routes.SEARCH) { goTab(nav, route, Routes.SEARCH) }
        BottomItem(Icons.Filled.VideoLibrary, "Library", route == Routes.LIBRARY) { goTab(nav, route, Routes.LIBRARY) }
        val mine = route?.startsWith("settings") == true
        Column(
            Modifier
                .tvClickable(RoundedCornerShape(10.dp), zoom = 1.04f) { goTab(nav, route, Routes.SETTINGS) }
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.then(if (mine) Modifier.border(2.dp, accent, RoundedCornerShape(6.dp)) else Modifier).padding(1.dp),
            ) { profile?.let { Avatar(it, 22) } }
            Spacer(Modifier.height(3.dp))
            Text("My FlexNet", color = if (mine) Color.White else Color(0xFFA8A8B0), fontSize = 10.sp, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun BottomItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .tvClickable(RoundedCornerShape(10.dp), zoom = 1.04f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = if (selected) accent else Color(0xFFA8A8B0), modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = if (selected) Color.White else Color(0xFFA8A8B0), fontSize = 10.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun SideRail(nav: NavHostController, route: String?) {
    val graph = LocalGraph.current
    val profile by graph.profiles.current.collectAsState()
    fun go(r: String) = goTab(nav, route, r)
    Column(
        Modifier
            .fillMaxHeight()
            .width(84.dp)
            .background(Color(0xFF0C0C0F))
            .safeDrawingPadding()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("F", color = Color(0xFFE50914), fontFamily = app.flexnet.ui.theme.LogoFont, fontSize = 34.sp)
        Spacer(Modifier.height(10.dp))
        profile?.let { p ->
            Box(Modifier.tvClickable(RoundedCornerShape(8.dp)) { nav.navigate(Routes.PROFILES) }.padding(4.dp)) {
                Avatar(p, 40)
            }
        }
        Spacer(Modifier.height(16.dp))
        RailItem(Icons.Filled.Search, "Search", route == Routes.SEARCH) { go(Routes.SEARCH) }
        RailItem(Icons.Filled.Home, "Home", route == Routes.HOME) { go(Routes.HOME) }
        RailItem(Icons.Filled.VideoLibrary, "Library", route == Routes.LIBRARY) { go(Routes.LIBRARY) }
        RailItem(Icons.Filled.Settings, "Settings", route?.startsWith("settings") == true) { go(Routes.SETTINGS) }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .width(76.dp)
            .tvClickable(RoundedCornerShape(10.dp), zoom = 1.04f, onClick = onClick)
            .background(if (selected) accent.copy(alpha = 0.18f) else Color.Transparent)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = if (selected) accent else Color(0xFFC8C8D0), modifier = Modifier.size(26.dp))
        Text(label, color = if (selected) Color.White else Color(0xFFA8A8B0), fontSize = 11.sp, maxLines = 1, softWrap = false)
    }
}
