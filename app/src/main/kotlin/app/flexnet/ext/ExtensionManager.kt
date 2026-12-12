package app.flexnet.ext

import android.content.Context
import android.content.res.AssetManager
import android.content.res.Resources
import android.net.Uri
import app.flexnet.api.MediaProvider
import app.flexnet.ext.cloudstream.CloudStreamProvider
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.cloudstream3.utils.extractorApis
import dalvik.system.PathClassLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** An installed CloudStream extension (.cs3 file). */
@Serializable
data class ExtensionInfo(
    /** The .cs3 file name. */
    val id: String,
    val name: String,
    /** Where it was installed from (URL or file name). */
    val source: String,
    val version: String = "",
    val enabled: Boolean = true,
    /** The repository it was installed from, if any (used for auto-update). */
    val repoUrl: String = "",
    /** The repository's internalName for this plugin, used to match updates. */
    val internalName: String = "",
)

/** A CloudStream repository (repo.json). */
@Serializable
data class RepositoryManifest(
    val name: String,
    val description: String? = null,
    val iconUrl: String? = null,
    val manifestVersion: Int = 1,
    val pluginLists: List<String> = emptyList(),
)

/** One entry of a CloudStream repository's plugins.json. */
@Serializable
data class RepoPlugin(
    val url: String,
    val name: String,
    val internalName: String = name,
    /** 0 = down, 1 = ok, 2 = slow, 3 = beta. */
    val status: Int = 1,
    val version: Int = 0,
    val apiVersion: Int = 1,
    val authors: List<String> = emptyList(),
    val description: String? = null,
    val tvTypes: List<String>? = null,
    val language: String? = null,
    val iconUrl: String? = null,
)

/** A repository with its plugins. */
data class Repository(val manifest: RepositoryManifest, val plugins: List<RepoPlugin>) {
    val name: String get() = manifest.name
    val description: String get() = manifest.description.orEmpty()
}

@Serializable
data class SavedRepo(val url: String, val name: String)

@Serializable
private data class ExtensionsFile(
    val installed: List<ExtensionInfo> = emptyList(),
    val repositories: List<SavedRepo> = emptyList(),
)

/** Loaded provider plus the extension it came from. */
data class LoadedProvider(val provider: MediaProvider, val extension: ExtensionInfo)

/** A .cs3 plugin that is loaded in memory. */
private class LoadedPlugin(val plugin: BasePlugin, val lastModified: Long, val apis: List<MainAPI>)

/**
 * Installs, loads and updates CloudStream extensions.
 *
 * A .cs3 file is a zip holding `classes.dex` and `manifest.json`. FlexNet loads the dex,
 * creates the class named by `pluginClassName` and calls `load()`, the way CloudStream does.
 * The plugin registers `MainAPI`s, which are shown to the UI through [CloudStreamProvider].
 */
class ExtensionManager(
    private val context: Context,
    private val client: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val loadLock = Mutex()
    private val file = File(context.filesDir, "extensions.json")
    private val pluginDir = File(context.filesDir, "cloudstream").apply { mkdirs() }

    private val initial = load()
    private val _installed = MutableStateFlow(initial.installed)
    val installed: StateFlow<List<ExtensionInfo>> = _installed.asStateFlow()
    private val _repos = MutableStateFlow(initial.repositories)
    val repositories: StateFlow<List<SavedRepo>> = _repos.asStateFlow()

    private val _providers = MutableStateFlow<List<LoadedProvider>>(emptyList())
    val providers: StateFlow<List<LoadedProvider>> = _providers.asStateFlow()

    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors: StateFlow<Map<String, String>> = _errors.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val prefs = context.getSharedPreferences("extensions", Context.MODE_PRIVATE)
    private val _autoUpdate = MutableStateFlow(prefs.getBoolean("auto_update", true))
    val autoUpdate: StateFlow<Boolean> = _autoUpdate.asStateFlow()
    private val _lastUpdateReport = MutableStateFlow<String?>(null)
    val lastUpdateReport: StateFlow<String?> = _lastUpdateReport.asStateFlow()

    /** Absolute .cs3 path → loaded plugin. */
    private val loaded = mutableMapOf<String, LoadedPlugin>()

    /** One adapter per MainAPI, so cached episode data survives reloads. */
    private val adapters = mutableMapOf<MainAPI, CloudStreamProvider>()

    /** Sources registered without a .cs3 file. Used by tests. */
    @androidx.annotation.VisibleForTesting
    internal val extraApis = mutableListOf<MainAPI>()

    fun setAutoUpdate(on: Boolean) {
        _autoUpdate.value = on
        prefs.edit().putBoolean("auto_update", on).apply()
    }

    init {
        scope.launch {
            reload()
            if (_autoUpdate.value) runCatching { updateAll() }
        }
    }

    fun provider(id: String): MediaProvider? = _providers.value.firstOrNull { it.provider.id == id }?.provider

    /** Plugin settings screen, if the extension has one. */
    fun openSettingsAction(id: String): ((Context) -> Unit)? =
        (loaded[File(pluginDir, id).absolutePath]?.plugin as? Plugin)?.openSettings

    // ---------------------------------------------------------------- loading

    suspend fun reload() = withContext(Dispatchers.IO) {
        loadLock.withLock {
            _loading.value = true
            val result = mutableListOf<LoadedProvider>()
            val errors = mutableMapOf<String, String>()
            val wanted = _installed.value.filter { it.enabled }.map { File(pluginDir, it.id).absolutePath }.toSet()
            // Unload plugins that were disabled, removed or replaced.
            loaded.keys.filter { it !in wanted }.forEach { unloadPlugin(it) }
            for (ext in _installed.value.filter { it.enabled }) {
                runCatching { loadPlugin(File(pluginDir, ext.id)) }
                    .onSuccess { p ->
                        if (p.apis.isEmpty()) errors[ext.id] = "The extension registered no sources"
                        p.apis.forEach { api ->
                            val adapter = synchronized(adapters) { adapters.getOrPut(api) { CloudStreamProvider(api) } }
                            result += LoadedProvider(adapter, ext)
                        }
                    }
                    .onFailure { errors[ext.id] = it.message ?: it.javaClass.simpleName }
            }
            val extra = ExtensionInfo("test", "Test", "test")
            extraApis.forEach { api ->
                result += LoadedProvider(synchronized(adapters) { adapters.getOrPut(api) { CloudStreamProvider(api) } }, extra)
            }
            _providers.value = result
            _errors.value = errors
            _loading.value = false
        }
    }

    private fun loadPlugin(f: File): LoadedPlugin {
        if (!f.exists()) throw IOException("Extension file missing")
        val path = f.absolutePath
        loaded[path]?.let { if (it.lastModified == f.lastModified()) return it else unloadPlugin(path) }

        // Android 14+ refuses to load writable dex files.
        f.setReadOnly()
        val manifest = ZipFile(f).use { zip ->
            val entry = zip.getEntry("manifest.json") ?: throw IOException("Not a CloudStream extension (no manifest.json)")
            json.decodeFromString<PluginManifest>(zip.getInputStream(entry).bufferedReader().readText())
        }
        val className = manifest.pluginClassName ?: throw IOException("manifest.json has no pluginClassName")
        val loader = PathClassLoader(path, context.classLoader)
        val plugin = try {
            loader.loadClass(className).getDeclaredConstructor().newInstance() as BasePlugin
        } catch (e: LinkageError) {
            throw IOException("Built for a newer or older CloudStream (${e.message})", e)
        }
        plugin.filename = path
        if (manifest.requiresResources && plugin is Plugin) {
            @Suppress("DEPRECATION")
            plugin.resources = runCatching {
                val assets = AssetManager::class.java.getDeclaredConstructor().newInstance()
                AssetManager::class.java.getMethod("addAssetPath", String::class.java).invoke(assets, path)
                Resources(assets, context.resources.displayMetrics, context.resources.configuration)
            }.getOrNull()
        }
        try {
            if (plugin is Plugin) plugin.load(context) else plugin.load()
        } catch (t: Throwable) {
            removeRegistrations(path)
            throw IOException("Extension failed to start: ${t.message ?: t.javaClass.simpleName}", t)
        }
        val apis = APIHolder.allProviders.filter { it.sourcePlugin == path }
        return LoadedPlugin(plugin, f.lastModified(), apis).also { loaded[path] = it }
    }

    private fun unloadPlugin(path: String) {
        val p = loaded.remove(path) ?: return
        runCatching { p.plugin.beforeUnload() }
        p.apis.forEach { api -> synchronized(adapters) { adapters.remove(api) } }
        removeRegistrations(path)
    }

    private fun removeRegistrations(path: String) {
        APIHolder.apis.filter { it.sourcePlugin == path }.forEach { APIHolder.removePluginMapping(it) }
        APIHolder.allProviders.withLock { APIHolder.allProviders.removeAll { it.sourcePlugin == path } }
        extractorApis.withLock { extractorApis.removeAll { it.sourcePlugin == path } }
    }

    // ---------------------------------------------------------------- install / remove

    private fun load(): ExtensionsFile =
        runCatching { json.decodeFromString<ExtensionsFile>(file.readText()) }.getOrDefault(ExtensionsFile())

    private fun persist() {
        val text = json.encodeToString(ExtensionsFile.serializer(), ExtensionsFile(_installed.value, _repos.value))
        scope.launch { lock.withLock { file.writeText(text) } }
    }

    private fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun fileNameFor(url: String, internalName: String = ""): String =
        safe(internalName.ifBlank { Uri.parse(url).lastPathSegment?.substringBeforeLast('.') ?: "extension" }) + ".cs3"

    suspend fun installFromUrl(url: String, version: String = "", repoUrl: String = "", internalName: String = ""): String =
        withContext(Dispatchers.IO) {
            installBytes(fileNameFor(url, internalName), downloadBytes(url), url, version, repoUrl, internalName)
        }

    suspend fun installFromFile(uri: Uri): String = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Cannot read file")
        val name = fileNameFor(uri.lastPathSegment?.substringAfterLast('/') ?: "extension.cs3")
        installBytes(name, bytes, name, "", "", "")
    }

    suspend fun install(plugin: RepoPlugin, repoUrl: String): String =
        installFromUrl(plugin.url, plugin.version.toString(), repoUrl, plugin.internalName)

    private suspend fun installBytes(
        fileName: String, bytes: ByteArray, source: String, version: String, repoUrl: String, internalName: String,
    ): String {
        val target = File(pluginDir, fileName)
        val name = loadLock.withLock {
            unloadPlugin(target.absolutePath)
            if (target.exists()) { target.setWritable(true); target.delete() }
            target.writeBytes(bytes)
            val p = runCatching { loadPlugin(target) }.getOrElse { target.delete(); throw it }
            p.apis.joinToString { it.name }.ifBlank { fileName.removeSuffix(".cs3") }
        }
        val info = ExtensionInfo(fileName, name, source, version, repoUrl = repoUrl, internalName = internalName)
        _installed.update { list -> list.filterNot { it.id == fileName } + info }
        persist()
        reload()
        return name
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        _installed.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }
        persist()
        reload()
    }

    suspend fun uninstall(id: String) {
        _installed.value.firstOrNull { it.id == id } ?: return
        _installed.update { list -> list.filterNot { it.id == id } }
        persist()
        reload()
        withContext(Dispatchers.IO) { File(pluginDir, id).let { it.setWritable(true); it.delete() } }
    }

    // ---------------------------------------------------------------- updates

    /**
     * Installs newer versions listed by the saved repositories, and downloads again any
     * extension that failed to load. Returns a summary.
     */
    suspend fun updateAll(): String = withContext(Dispatchers.IO) {
        val updated = mutableListOf<String>()
        val repaired = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (repo in _repos.value) {
            val r = runCatching { fetchRepository(repo.url) }.getOrNull() ?: continue
            for (p in r.plugins) {
                val ext = _installed.value.firstOrNull {
                    it.source == p.url || (it.repoUrl == repo.url && (it.internalName == p.internalName || it.name == p.name))
                } ?: continue
                if (p.version.toString() != ext.version) {
                    runCatching { installFromUrl(p.url, p.version.toString(), repo.url, p.internalName) }
                        .onSuccess { updated += ext.name }.onFailure { failed += ext.name }
                }
            }
        }
        for (ext in _installed.value) {
            if (!ext.enabled || ext.id !in _errors.value || ext.name in updated) continue
            if (!ext.source.startsWith("http")) { failed += ext.name; continue }
            runCatching { installFromUrl(ext.source, ext.version, ext.repoUrl, ext.internalName) }
                .onSuccess { repaired += ext.name }
                .onFailure { failed += ext.name }
        }
        val report = buildList {
            if (updated.isNotEmpty()) add("Updated: ${updated.joinToString()}")
            if (repaired.isNotEmpty()) add("Repaired: ${repaired.joinToString()}")
            if (failed.isNotEmpty()) add("Still failing: ${failed.joinToString()}")
        }.joinToString("\n").ifEmpty { "Everything is up to date" }
        _lastUpdateReport.value = report
        report
    }

    // ---------------------------------------------------------------- repositories

    /**
     * Accepts what CloudStream accepts: a repo.json URL, `cloudstreamrepo://…`,
     * `https://cs.repo/?…`, or a short code (resolved through cutt.ly, or py.md with a leading "!").
     */
    suspend fun resolveRepoUrl(input: String): String = withContext(Dispatchers.IO) {
        val s = input.trim()
        val prefix = Regex("^(cloudstreamrepo://|https://cs\\.repo/\\??)")
        when {
            prefix.containsMatchIn(s) -> s.replace(prefix, "").let { if (it.startsWith("http")) it else "https://$it" }
            s.startsWith("http://") || s.startsWith("https://") -> s
            s.matches(Regex("^[a-zA-Z0-9!_-]+$")) -> {
                val shortener = if (s.startsWith("!")) "https://py.md/${s.removePrefix("!")}" else "https://cutt.ly/$s"
                val noRedirect = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
                noRedirect.newCall(Request.Builder().url(shortener).build()).execute().use { it.header("Location") }
                    ?.takeIf { it.startsWith("http") && !it.contains("/404") }
                    ?: throw IOException("Unknown repository code \"$s\"")
            }
            else -> throw IOException("Not a repository URL or code")
        }
    }

    suspend fun addRepository(input: String): Repository = withContext(Dispatchers.IO) {
        val url = resolveRepoUrl(input)
        val repo = fetchRepository(url)
        _repos.update { list -> list.filterNot { it.url == url } + SavedRepo(url, repo.name) }
        persist()
        repo
    }

    suspend fun fetchRepository(url: String): Repository = withContext(Dispatchers.IO) {
        val manifest = json.decodeFromString<RepositoryManifest>(download(url))
        val plugins = coroutineScope {
            manifest.pluginLists.map { listUrl ->
                async { runCatching { json.decodeFromString<List<RepoPlugin>>(download(listUrl)) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        }
        Repository(manifest, plugins.sortedBy { it.name.lowercase() })
    }

    fun removeRepository(url: String) {
        _repos.update { list -> list.filterNot { it.url == url } }
        persist()
    }

    private fun download(url: String): String =
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body!!.string()
        }

    private fun downloadBytes(url: String): ByteArray =
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body!!.bytes()
        }

    @Serializable
    private data class PluginManifest(
        val name: String? = null,
        val pluginClassName: String? = null,
        val requiresResources: Boolean = false,
        val version: Int? = null,
    )
}
