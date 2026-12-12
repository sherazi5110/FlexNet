package app.moviebox.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.moviebox.LocalGraph
import app.moviebox.ext.ExtensionInfo
import app.moviebox.ext.ExtensionKind
import app.moviebox.ext.Repository
import app.moviebox.ui.components.AppButton
import app.moviebox.ui.components.ConfirmDialog
import app.moviebox.ui.components.IconAction
import app.moviebox.ui.components.InputDialog
import app.moviebox.ui.components.SelectChip
import app.moviebox.ui.components.SettingHeader
import app.moviebox.ui.components.tvClickable
import kotlinx.coroutines.launch

private enum class AddKind(val title: String, val hint: String, val message: String) {
    CATALOG("Add JSON catalog", "https://example.com/catalog.json", "A JSON file listing titles and stream URLs. See the README for the format."),
    PLUGIN("Add plugin from URL", "https://example.com/my-plugin.jar", "A dexed .jar that implements app.moviebox.api.MediaProvider. Plugins run code inside the app: only install ones you trust."),
    REPO("Add repository", "https://example.com/repo.json", "A repository lists extensions you can install with one click."),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtensionsScreen() {
    val graph = LocalGraph.current
    val ext = graph.extensions
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed by ext.installed.collectAsState()
    val errors by ext.errors.collectAsState()
    val loading by ext.loading.collectAsState()
    val repos by ext.repositories.collectAsState()
    val autoUpdate by ext.autoUpdate.collectAsState()
    val report by ext.lastUpdateReport.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var adding by remember { mutableStateOf<AddKind?>(null) }
    var busy by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<ExtensionInfo?>(null) }
    val repoContents = remember { mutableStateMapOf<String, Result<Repository>>() }

    fun run(action: suspend () -> String) {
        busy = true
        scope.launch {
            runCatching { action() }
                .onSuccess { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Failed: ${it.message}", Toast.LENGTH_LONG).show() }
            busy = false
        }
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run { "Installed " + ext.installPluginFromFile(uri) }
    }

    SettingsPage("Extensions") {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SelectChip("Installed (${installed.size})", tab == 0) { tab = 0 }
            SelectChip("Repositories (${repos.size})", tab == 1) { tab = 1 }
        }
        if (busy || loading) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Working…", color = Color(0xFFA8A8B0))
            }
        }

        if (tab == 0) {
            FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Catalog URL", Icons.Filled.Link) { adding = AddKind.CATALOG }
                AppButton("Plugin URL", Icons.Filled.Download) { adding = AddKind.PLUGIN }
                AppButton("Plugin file", Icons.Filled.FolderOpen) { pickFile.launch(arrayOf("*/*")) }
                AppButton("Check for updates", Icons.Filled.SystemUpdate) { run { ext.updateAll() } }
                AppButton("Reload", Icons.Filled.Refresh) { run { ext.reload(); "Extensions reloaded" } }
            }
            app.moviebox.ui.components.SettingToggle(
                "Auto-update extensions",
                "On every start: install newer versions from your repositories and reinstall extensions that fail to load",
                autoUpdate,
            ) { ext.setAutoUpdate(it) }
            report?.let {
                Text("Last check: $it", color = Color(0xFFA8A8B0), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            SettingHeader("Installed")
            installed.forEach { info ->
                ExtensionRow(
                    info = info,
                    error = errors[info.id],
                    onToggle = { v -> run { ext.setEnabled(info.id, v); if (v) "Enabled ${info.name}" else "Disabled ${info.name}" } },
                    onRemove = if (info.kind == ExtensionKind.BUILTIN) null else ({ removing = info }),
                )
            }
        } else {
            FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Add repository", Icons.Filled.Add) { adding = AddKind.REPO }
            }
            if (repos.isEmpty()) {
                Text("No repositories yet.", color = Color(0xFFA8A8B0), modifier = Modifier.padding(16.dp))
            }
            repos.forEach { repo ->
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).background(Color(0xFF1E1E24), RoundedCornerShape(12.dp)).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Storage, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(repo.name, color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Text(repo.url, color = Color(0xFF8E8E96), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        }
                        AppButton("Browse") {
                            scope.launch { repoContents[repo.url] = runCatching { ext.fetchRepository(repo.url) } }
                        }
                        Spacer(Modifier.width(8.dp))
                        IconAction(Icons.Filled.Delete, "Remove repository") { ext.removeRepository(repo.url) }
                    }
                    repoContents[repo.url]?.let { result ->
                        result.onFailure { Text("Couldn't load: ${it.message}", color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 8.dp)) }
                        result.onSuccess { r ->
                            if (r.description.isNotBlank()) Text(r.description, color = Color(0xFFA8A8B0), modifier = Modifier.padding(top = 8.dp))
                            if (r.isCloudStream) {
                                Text(
                                    "This is a CloudStream repository. Its .cs3 plugins are built for the CloudStream app and can't run in MovieBox. " +
                                        "Use a MovieBox repository, a JSON catalog or a MovieBox plugin instead.",
                                    color = Color(0xFFFFB74D), modifier = Modifier.padding(top = 8.dp),
                                )
                            } else if (r.extensions.isEmpty()) {
                                Text("This repository lists no extensions.", color = Color(0xFFA8A8B0), modifier = Modifier.padding(top = 8.dp))
                            }
                            r.extensions.forEach { entry ->
                                val isInstalled = installed.any { it.source == entry.url }
                                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.name, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            listOf(entry.kind.name.lowercase(), entry.version, entry.language, entry.description).filter { it.isNotBlank() }.joinToString(" · "),
                                            color = Color(0xFF8E8E96), style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                    AppButton(if (isInstalled) "Update" else "Install", Icons.Filled.Download) {
                                        run { "Installed " + ext.install(entry, repo.url) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    adding?.let { kind ->
        InputDialog(kind.title, kind.hint, "", "Add", message = kind.message, onDismiss = { adding = null }) { url ->
            adding = null
            if (url.isBlank()) return@InputDialog
            when (kind) {
                AddKind.CATALOG -> run { "Installed " + ext.installCatalog(url) }
                AddKind.PLUGIN -> run { "Installed " + ext.installPluginFromUrl(url) }
                AddKind.REPO -> run {
                    val r = ext.addRepository(url)
                    repoContents[url] = Result.success(r)
                    tab = 1
                    if (r.isCloudStream) "Added ${r.name}, but it is a CloudStream repository" else "Added ${r.name}"
                }
            }
        }
    }
    removing?.let { info ->
        ConfirmDialog("Remove ${info.name}?", "The extension will be uninstalled.", "Remove", onDismiss = { removing = null }) {
            removing = null
            run { ext.uninstall(info.id); "Removed ${info.name}" }
        }
    }
}

@Composable
private fun ExtensionRow(info: ExtensionInfo, error: String?, onToggle: (Boolean) -> Unit, onRemove: (() -> Unit)?) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .tvClickable(RoundedCornerShape(12.dp), zoom = 1.01f) { onToggle(!info.enabled) }
            .background(Color(0xFF1E1E24))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Extension, null, tint = if (info.enabled) accent else Color(0xFF6E6E76), modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(info.name, color = Color.White, style = MaterialTheme.typography.titleMedium)
            val kind = when (info.kind) { ExtensionKind.BUILTIN -> "Built-in"; ExtensionKind.CATALOG -> "JSON catalog"; ExtensionKind.PLUGIN -> "Plugin" }
            Text(listOf(kind, info.version).filter { it.isNotBlank() }.joinToString(" · "), color = Color(0xFF8E8E96), style = MaterialTheme.typography.bodyMedium)
            if (error != null && info.enabled) {
                Spacer(Modifier.height(4.dp))
                Text("Error: $error", color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Switch(info.enabled, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.White))
        if (onRemove != null) {
            Spacer(Modifier.width(10.dp))
            IconAction(Icons.Filled.Delete, "Remove", onClick = onRemove)
        }
    }
}
