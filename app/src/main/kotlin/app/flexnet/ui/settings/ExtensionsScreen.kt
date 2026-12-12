package app.flexnet.ui.settings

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
import androidx.compose.material.icons.filled.Settings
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
import app.flexnet.LocalGraph
import app.flexnet.ext.ExtensionInfo
import app.flexnet.ext.Repository
import app.flexnet.ui.components.AppButton
import app.flexnet.ui.components.ConfirmDialog
import app.flexnet.ui.components.IconAction
import app.flexnet.ui.components.InputDialog
import app.flexnet.ui.components.SelectChip
import app.flexnet.ui.components.SettingHeader
import app.flexnet.ui.components.tvClickable
import kotlinx.coroutines.launch

private enum class AddKind(val title: String, val hint: String, val message: String) {
    EXTENSION(
        "Add extension from URL", "https://example.com/MyExtension.cs3",
        "A CloudStream extension (.cs3). Extensions run code inside the app: only install ones you trust.",
    ),
    REPO(
        "Add repository", "https://example.com/repo.json",
        "A CloudStream repository: a repo.json URL, a cloudstreamrepo:// link or a repository short code.",
    ),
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
        if (uri != null) run { "Installed " + ext.installFromFile(uri) }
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
                AppButton("Add repository", Icons.Filled.Add) { adding = AddKind.REPO }
                AppButton("Extension URL", Icons.Filled.Link) { adding = AddKind.EXTENSION }
                AppButton("Extension file", Icons.Filled.FolderOpen) { pickFile.launch(arrayOf("*/*")) }
                AppButton("Check for updates", Icons.Filled.SystemUpdate) { run { ext.updateAll() } }
                AppButton("Reload", Icons.Filled.Refresh) { run { ext.reload(); "Extensions reloaded" } }
            }
            app.flexnet.ui.components.SettingToggle(
                "Auto-update extensions",
                "On every start: install newer versions from your repositories and reinstall extensions that fail to load",
                autoUpdate,
            ) { ext.setAutoUpdate(it) }
            report?.let {
                Text("Last check: $it", color = Color(0xFFA8A8B0), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            SettingHeader("Installed")
            if (installed.isEmpty()) {
                Text(
                    "No extensions yet. Add a CloudStream repository, then install extensions from the Repositories tab.",
                    color = Color(0xFFA8A8B0), modifier = Modifier.padding(16.dp),
                )
            }
            installed.forEach { info ->
                val settings = if (info.enabled && !loading) ext.openSettingsAction(info.id) else null
                ExtensionRow(
                    info = info,
                    error = errors[info.id],
                    onToggle = { v -> run { ext.setEnabled(info.id, v); if (v) "Enabled ${info.name}" else "Disabled ${info.name}" } },
                    onSettings = settings?.let { open ->
                        {
                            runCatching { open(context) }.onFailure {
                                Toast.makeText(context, "This extension's settings can't open in FlexNet: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onRemove = { removing = info },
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
                            if (r.plugins.isEmpty()) {
                                Text("This repository lists no extensions.", color = Color(0xFFA8A8B0), modifier = Modifier.padding(top = 8.dp))
                            }
                            r.plugins.forEach { p ->
                                val current = installed.firstOrNull {
                                    it.source == p.url || (it.repoUrl == repo.url && it.internalName == p.internalName)
                                }
                                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(p.name, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                                        val status = when (p.status) { 0 -> "down"; 2 -> "slow"; 3 -> "beta"; else -> "" }
                                        Text(
                                            listOf("v${p.version}", p.language.orEmpty(), p.tvTypes.orEmpty().joinToString(), status, p.description.orEmpty())
                                                .filter { it.isNotBlank() }.joinToString(" · "),
                                            color = Color(0xFF8E8E96), style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                                        )
                                    }
                                    val label = when {
                                        current == null -> "Install"
                                        current.version != p.version.toString() -> "Update"
                                        else -> "Reinstall"
                                    }
                                    AppButton(label, Icons.Filled.Download) {
                                        run { "Installed " + ext.install(p, repo.url) }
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
                AddKind.EXTENSION -> run { "Installed " + ext.installFromUrl(url.trim()) }
                AddKind.REPO -> run {
                    val resolved = ext.resolveRepoUrl(url)
                    val r = ext.addRepository(resolved)
                    repoContents[resolved] = Result.success(r)
                    tab = 1
                    "Added ${r.name} (${r.plugins.size} extensions)"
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
private fun ExtensionRow(
    info: ExtensionInfo,
    error: String?,
    onToggle: (Boolean) -> Unit,
    onSettings: (() -> Unit)?,
    onRemove: (() -> Unit)?,
) {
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
            Text(listOf("CloudStream", info.version.let { if (it.isBlank()) it else "v$it" }).filter { it.isNotBlank() }.joinToString(" · "), color = Color(0xFF8E8E96), style = MaterialTheme.typography.bodyMedium)
            if (error != null && info.enabled) {
                Spacer(Modifier.height(4.dp))
                Text("Error: $error", color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Switch(info.enabled, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.White))
        if (onSettings != null) {
            Spacer(Modifier.width(10.dp))
            IconAction(Icons.Filled.Settings, "Extension settings", onClick = onSettings)
        }
        if (onRemove != null) {
            Spacer(Modifier.width(10.dp))
            IconAction(Icons.Filled.Delete, "Remove", onClick = onRemove)
        }
    }
}
