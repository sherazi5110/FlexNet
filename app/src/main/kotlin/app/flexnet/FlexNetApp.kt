package app.flexnet

import android.app.Application
import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import app.flexnet.api.MediaDetails
import app.flexnet.api.MediaItem
import app.flexnet.data.ProfileStore
import app.flexnet.data.itemKey
import app.flexnet.ext.ExtensionManager
import app.flexnet.skip.SkipService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class FlexNetApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        // CloudStream extensions read the context for storage, WebView and toasts.
        com.lagradost.cloudstream3.CloudStreamApp.context = this
        graph = AppGraph(this)
    }
}

class AppGraph(context: Context) {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** Optional TheIntroDB API key (higher rate limits). Shared by all profiles. */
    val theIntroDbKey = MutableStateFlow(prefs.getString("tidb_key", "").orEmpty())

    fun setTheIntroDbKey(key: String) {
        theIntroDbKey.value = key
        prefs.edit().putString("tidb_key", key).apply()
    }

    val profiles = ProfileStore(context.filesDir)
    val extensions = ExtensionManager(context, http)
    val skip = SkipService(http) { theIntroDbKey.value }
    val metadata = app.flexnet.meta.MetadataService(http)
    val cache = MediaCache(this)

    /** The "Who's watching?" screen is shown on every app start. */
    var profilePickedThisSession = false

    /** The startup logo animation plays once per app start. */
    var introPlayedThisSession = false
    val introEnabled = MutableStateFlow(prefs.getBoolean("intro", true))

    fun setIntroEnabled(on: Boolean) {
        introEnabled.value = on
        prefs.edit().putBoolean("intro", on).apply()
    }
}

/** Remembers the items the UI has shown, so screens can be opened by key. */
class MediaCache(private val graph: AppGraph) {
    private val items = ConcurrentHashMap<String, MediaItem>()
    private val details = ConcurrentHashMap<String, MediaDetails>()

    fun put(item: MediaItem): String = itemKey(item).also { items[it] = item }

    fun item(key: String): MediaItem? = items[key]
        ?: graph.profiles.data.value.let { d ->
            d.history.firstOrNull { it.key == key }?.item ?: d.myList.firstOrNull { itemKey(it) == key }
        }

    suspend fun details(key: String): MediaDetails {
        details[key]?.let { return it }
        val item = item(key) ?: error("This title is no longer available")
        graph.extensions.loading.first { !it }
        val provider = graph.extensions.provider(item.providerId)
            ?: error("The extension for this title is not installed or is disabled")
        val d = provider.details(item).let { it.copy(item = it.item.copy(providerId = provider.id)) }
            .let { if (graph.profiles.data.value.settings.imdbMetadata) graph.metadata.enrich(it) else it }
        details[key] = d
        return d
    }
}

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("No AppGraph") }
