package app.moviebox.ext

import android.content.Context
import android.net.Uri
import app.moviebox.api.MediaProvider
import dalvik.system.DexClassLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
import java.util.ServiceLoader

@Serializable
enum class ExtensionKind { BUILTIN, CATALOG, PLUGIN }

@Serializable
data class ExtensionInfo(
    /** Catalog: the catalog id. Plugin: the jar's file name. */
    val id: String,
    val name: String,
    val kind: ExtensionKind,
    /** Where it was installed from (URL or file name). */
    val source: String,
    val version: String = "",
    val enabled: Boolean = true,
    /** The repository it was installed from, if any (used for auto-update). */
    val repoUrl: String = "",
)

/** A repository lists extensions that can be installed with one click. */
@Serializable
data class Repository(
    val name: String,
    val description: String = "",
    val extensions: List<RepoEntry> = emptyList(),
    /** Present in CloudStream repositories, whose .cs3 plugins MovieBox cannot run. */
    val pluginLists: List<String> = emptyList(),
) {
    val isCloudStream: Boolean get() = extensions.isEmpty() && pluginLists.isNotEmpty()
}

@Serializable
data class RepoEntry(
    val name: String,
    val url: String,
    val kind: ExtensionKind = ExtensionKind.PLUGIN,
    val version: String = "",
    val description: String = "",
    val language: String = "",
    val iconUrl: String? = null,
)

@Serializable
data class SavedRepo(val url: String, val name: String)

@Serializable
private data class ExtensionsFile(
    val installed: List<ExtensionInfo> = emptyList(),
    val repositories: List<SavedRepo> = emptyList(),
)

/** Loaded provider plus the extension it came from. */
data class LoadedProvider(val provider: MediaProvider, val extension: ExtensionInfo)

class ExtensionManager(
    private val context: Context,
    private val client: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val host = HttpHost(client)
    private val file = File(context.filesDir, "extensions.json")
    private val pluginDir = File(context.filesDir, "plugins").apply { mkdirs() }
    private val catalogDir = File(context.filesDir, "catalogs").apply { mkdirs() }

    private val _state = MutableStateFlow(load())
    val installed: StateFlow<List<ExtensionInfo>> get() = _installed
    private val _installed = MutableStateFlow(_state.value.installed)
    private val _repos = MutableStateFlow(_state.value.repositories)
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

    fun setAutoUpdate(on: Boolean) {
        _autoUpdate.value = on
        prefs.edit().putBoolean("auto_update", on).apply()
    }

    init {
        if (_installed.value.none { it.kind == ExtensionKind.BUILTIN }) {
            _installed.value = listOf(DEMO_INFO) + _installed.value
            persist()
        }
        scope.launch {
            reload()
            if (_autoUpdate.value) runCatching { updateAll() }
        }
    }

    /**
     * Updates extensions whose repository lists a newer version, and reinstalls any
     * extension that failed to load (download again from its source). Returns a summary.
     */
    suspend fun updateAll(): String = withContext(Dispatchers.IO) {
        val updated = mutableListOf<String>()
        val repaired = mutableListOf<String>()
        val failed = mutableListOf<String>()
        // 1. Newer versions in saved repositories.
        for (repo in _repos.value) {
            val r = runCatching { fetchRepository(repo.url) }.getOrNull() ?: continue
            for (entry in r.extensions) {
                val ext = _installed.value.firstOrNull { it.source == entry.url || (it.repoUrl == repo.url && it.name == entry.name) }
                    ?: continue
                if (entry.version.isNotBlank() && entry.version != ext.version) {
                    runCatching { reinstall(ext, entry.url, entry.version, repo.url) }
                        .onSuccess { updated += ext.name }.onFailure { failed += ext.name }
                }
            }
        }
        // 2. Broken extensions: uninstall and install again from their source.
        for (ext in _installed.value) {
            if (ext.kind == ExtensionKind.BUILTIN || !ext.enabled || ext.id !in _errors.value) continue
            if (!ext.source.startsWith("http")) { failed += ext.name; continue }
            runCatching { reinstall(ext, ext.source, ext.version, ext.repoUrl) }
                .onSuccess { if (ext.id !in _errors.value) repaired += ext.name else failed += ext.name }
                .onFailure { failed += ext.name }
        }
        if (updated.isNotEmpty() || repaired.isNotEmpty()) reload()
        val report = buildList {
            if (updated.isNotEmpty()) add("Updated: ${updated.joinToString()}")
            if (repaired.isNotEmpty()) add("Repaired: ${repaired.joinToString()}")
            if (failed.isNotEmpty()) add("Still failing: ${failed.joinToString()}")
        }.joinToString("\n").ifEmpty { "Everything is up to date" }
        _lastUpdateReport.value = report
        report
    }

    private suspend fun reinstall(ext: ExtensionInfo, url: String, version: String, repoUrl: String) {
        when (ext.kind) {
            ExtensionKind.PLUGIN -> {
                File(pluginDir, ext.id).let { it.setWritable(true); it.delete() }
                installPluginFromUrl(url, version, repoUrl)
            }
            ExtensionKind.CATALOG -> {
                File(catalogDir, "${safe(ext.id)}.json").delete()
                installCatalog(url, version, repoUrl)
            }
            ExtensionKind.BUILTIN -> Unit
        }
    }

    fun provider(id: String): MediaProvider? = _providers.value.firstOrNull { it.provider.id == id }?.provider

    private fun load(): ExtensionsFile =
        runCatching { json.decodeFromString<ExtensionsFile>(file.readText()) }.getOrDefault(ExtensionsFile())

    private fun persist() {
        val text = json.encodeToString(ExtensionsFile.serializer(), ExtensionsFile(_installed.value, _repos.value))
        scope.launch { lock.withLock { file.writeText(text) } }
    }

    suspend fun reload() = withContext(Dispatchers.IO) {
        _loading.value = true
        val loaded = mutableListOf<LoadedProvider>()
        val errors = mutableMapOf<String, String>()
        for (ext in _installed.value.filter { it.enabled }) {
            runCatching { instantiate(ext) }
                .onSuccess { list -> list.forEach { p -> p.attach(host); loaded += LoadedProvider(p, ext) } }
                .onFailure { errors[ext.id] = it.message ?: it.javaClass.simpleName }
        }
        _providers.value = loaded
        _errors.value = errors
        _loading.value = false
    }

    private fun instantiate(ext: ExtensionInfo): List<MediaProvider> = when (ext.kind) {
        ExtensionKind.BUILTIN -> listOf(
            JsonCatalogProvider(json.decodeFromString(context.assets.open("demo_catalog.json").bufferedReader().readText()))
        )
        ExtensionKind.CATALOG -> {
            val f = File(catalogDir, "${safe(ext.id)}.json")
            // Refresh from the URL, fall back to the cached copy when offline.
            val text = runCatching { download(ext.source) }.onSuccess { f.writeText(it) }.getOrElse { f.readText() }
            listOf(JsonCatalogProvider(json.decodeFromString(text), ext.id))
        }
        ExtensionKind.PLUGIN -> loadPlugin(File(pluginDir, ext.id))
    }

    private fun loadPlugin(jar: File): List<MediaProvider> {
        if (!jar.exists()) throw IOException("Plugin file missing")
        // Android 14+ refuses to load writable dex files.
        jar.setReadOnly()
        val optimized = File(context.codeCacheDir, "plugins").apply { mkdirs() }
        val loader = DexClassLoader(jar.absolutePath, optimized.absolutePath, null, javaClass.classLoader)
        val providers = ServiceLoader.load(MediaProvider::class.java, loader).toList()
        if (providers.isEmpty()) throw IOException("No MediaProvider found (missing META-INF/services entry?)")
        return providers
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

    private fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun addOrReplace(info: ExtensionInfo) {
        _installed.update { list -> list.filterNot { it.id == info.id } + info }
        persist()
    }

    /** Installs a JSON catalog from a URL. Returns its name. */
    suspend fun installCatalog(url: String, version: String = "", repoUrl: String = ""): String = withContext(Dispatchers.IO) {
        val text = download(url)
        val catalog = json.decodeFromString<Catalog>(text)
        File(catalogDir, "${safe(catalog.id)}.json").writeText(text)
        addOrReplace(ExtensionInfo(catalog.id, catalog.name, ExtensionKind.CATALOG, url, version, repoUrl = repoUrl))
        reload()
        catalog.name
    }

    suspend fun installPluginFromUrl(url: String, version: String = "", repoUrl: String = ""): String = withContext(Dispatchers.IO) {
        val name = safe(Uri.parse(url).lastPathSegment ?: "plugin.jar").let { if (it.endsWith(".jar") || it.endsWith(".apk")) it else "$it.jar" }
        installPluginBytes(name, downloadBytes(url), url, version, repoUrl)
    }

    suspend fun installPluginFromFile(uri: Uri): String = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Cannot read file")
        val name = safe(uri.lastPathSegment?.substringAfterLast('/') ?: "plugin.jar").let { if (it.endsWith(".jar") || it.endsWith(".apk")) it else "$it.jar" }
        installPluginBytes(name, bytes, name, "", "")
    }

    private suspend fun installPluginBytes(fileName: String, bytes: ByteArray, source: String, version: String, repoUrl: String): String {
        val target = File(pluginDir, fileName)
        if (target.exists()) { target.setWritable(true); target.delete() }
        target.writeBytes(bytes)
        val providers = runCatching { loadPlugin(target) }.getOrElse { target.delete(); throw it }
        val name = providers.joinToString { it.name }
        addOrReplace(ExtensionInfo(fileName, name, ExtensionKind.PLUGIN, source, version, repoUrl = repoUrl))
        reload()
        return name
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        _installed.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }
        persist()
        reload()
    }

    suspend fun uninstall(id: String) {
        val ext = _installed.value.firstOrNull { it.id == id } ?: return
        if (ext.kind == ExtensionKind.BUILTIN) return
        withContext(Dispatchers.IO) {
            when (ext.kind) {
                ExtensionKind.PLUGIN -> File(pluginDir, ext.id).let { it.setWritable(true); it.delete() }
                ExtensionKind.CATALOG -> File(catalogDir, "${safe(ext.id)}.json").delete()
                ExtensionKind.BUILTIN -> Unit
            }
        }
        _installed.update { list -> list.filterNot { it.id == id } }
        persist()
        reload()
    }

    suspend fun addRepository(url: String): Repository = withContext(Dispatchers.IO) {
        val repo = json.decodeFromString<Repository>(download(url))
        _repos.update { list -> list.filterNot { it.url == url } + SavedRepo(url, repo.name) }
        persist()
        repo
    }

    suspend fun fetchRepository(url: String): Repository = withContext(Dispatchers.IO) {
        json.decodeFromString<Repository>(download(url))
    }

    fun removeRepository(url: String) {
        _repos.update { list -> list.filterNot { it.url == url } }
        persist()
    }

    suspend fun install(entry: RepoEntry, repoUrl: String = ""): String = when (entry.kind) {
        ExtensionKind.CATALOG -> installCatalog(entry.url, entry.version, repoUrl)
        else -> installPluginFromUrl(entry.url, entry.version, repoUrl)
    }

    companion object {
        val DEMO_INFO = ExtensionInfo("demo", "Open Movies (demo)", ExtensionKind.BUILTIN, "built-in", "1.0")
    }
}
