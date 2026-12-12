package app.flexnet.ui.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flexnet.LocalGraph
import app.flexnet.data.Profile
import app.flexnet.ui.components.AppButton
import app.flexnet.ui.components.Avatar
import app.flexnet.ui.components.ConfirmDialog
import app.flexnet.ui.components.tvClickable
import app.flexnet.ui.theme.ProfileColors

private const val MAX_PROFILES = 8

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(onPicked: () -> Unit, onEdit: (String) -> Unit) {
    val graph = LocalGraph.current
    val file by graph.profiles.profiles.collectAsState()
    var manage by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0C0C0F)).verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        app.flexnet.ui.theme.Wordmark(Modifier.align(Alignment.Start))
        Spacer(Modifier.height(24.dp))
        Text(if (manage) "Manage profiles" else "Who's watching?", color = Color.White, style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(36.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            file.profiles.forEachIndexed { i, p ->
                ProfileTile(p, manage, if (i == 0) Modifier.focusRequester(first) else Modifier) {
                    if (manage) onEdit(p.id) else { graph.profiles.select(p); onPicked() }
                }
            }
            if (file.profiles.size < MAX_PROFILES) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(120.dp)) {
                    Box(
                        Modifier.size(110.dp).tvClickable(RoundedCornerShape(16.dp)) { onEdit("new") }
                            .border(2.dp, Color(0xFF55555E), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Add, "Add profile", tint = Color(0xFFC8C8D0), modifier = Modifier.size(48.dp)) }
                    Spacer(Modifier.height(10.dp))
                    Text("Add profile", color = Color(0xFFA8A8B0), textAlign = TextAlign.Center)
                }
            }
        }
        Spacer(Modifier.height(44.dp))
        AppButton(if (manage) "Done" else "Manage profiles", if (manage) null else Icons.Filled.Edit) { manage = !manage }
    }
}

@Composable
private fun ProfileTile(p: Profile, manage: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(120.dp)) {
        Box(modifier.tvClickable(RoundedCornerShape(16.dp), zoom = 1.08f, onClick = onClick)) {
            Avatar(p, 110)
            if (manage) {
                Box(Modifier.size(110.dp).background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Edit, "Edit", tint = Color.White, modifier = Modifier.size(36.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(p.name, color = Color(0xFFE0E0E6), textAlign = TextAlign.Center, maxLines = 2)
    }
}

private val Emojis = listOf("", "😀", "😎", "🦊", "🐼", "🐯", "🦁", "🐸", "👽", "🤖", "🎮", "🍿", "⭐", "🔥", "🌙", "👑")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditScreen(id: String, done: () -> Unit) {
    val graph = LocalGraph.current
    val file by graph.profiles.profiles.collectAsState()
    val existing = file.profiles.firstOrNull { it.id == id }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var color by remember { mutableIntStateOf(existing?.colorIndex ?: (file.profiles.size % ProfileColors.size)) }
    var avatar by remember { mutableStateOf(existing?.avatar ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val preview = Profile(id, name.ifBlank { "?" }, color, avatar)

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0C0C0F)).verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Text(if (existing == null) "Add profile" else "Edit profile", color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(preview, 96)
                Spacer(Modifier.width(24.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(24) }, singleLine = true,
                    label = { Text("Name") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(28.dp))
            Text("Colour", color = Color(0xFFA8A8B0), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ProfileColors.forEachIndexed { i, c ->
                    Box(
                        Modifier.size(48.dp).tvClickable(CircleShape) { color = i }.background(c)
                            .then(if (i == color) Modifier.border(4.dp, Color.White, CircleShape) else Modifier),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("Avatar", color = Color(0xFFA8A8B0), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Emojis.forEach { e ->
                    Box(
                        Modifier.size(52.dp).tvClickable(RoundedCornerShape(10.dp)) { avatar = e }
                            .background(if (e == avatar) MaterialTheme.colorScheme.primary else Color(0xFF24242B)),
                        contentAlignment = Alignment.Center,
                    ) { Text(e.ifEmpty { name.take(1).uppercase().ifEmpty { "A" } }, fontSize = 24.sp, color = Color.White) }
                }
            }
            Spacer(Modifier.height(32.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppButton("Save", primary = true) {
                    if (existing == null) graph.profiles.create(name, color, avatar)
                    else graph.profiles.update(existing.copy(name = name.trim().ifEmpty { existing.name }, colorIndex = color, avatar = avatar))
                    done()
                }
                AppButton("Cancel", onClick = done)
                if (existing != null && file.profiles.size > 1) {
                    AppButton("Delete profile", Icons.Filled.Delete) { confirmDelete = true }
                }
            }
        }
    }
    if (confirmDelete && existing != null) {
        ConfirmDialog(
            "Delete ${existing.name}?",
            "This profile's history, My List and settings will be removed.",
            "Delete",
            onDismiss = { confirmDelete = false },
        ) { graph.profiles.delete(existing.id); confirmDelete = false; done() }
    }
}
