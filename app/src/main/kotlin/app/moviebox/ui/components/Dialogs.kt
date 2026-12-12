package app.moviebox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** A list of options; works with touch and D-pad. Focus starts on the selected option. */
@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    subtitle: ((T) -> String?)? = null,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val focus = remember { FocusRequester() }
        val start = options.indexOf(selected).coerceAtLeast(0)
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = (start - 2).coerceAtLeast(0))
        Column(
            Modifier
                .widthIn(min = 300.dp, max = 520.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1E1E24))
                .padding(vertical = 16.dp),
        ) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            LazyColumn(state = listState, modifier = Modifier.heightIn(max = 460.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
                itemsIndexed(options) { i, option ->
                    val isSel = option == selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (i == start) Modifier.focusRequester(focus) else Modifier)
                            .tvClickable(RoundedCornerShape(10.dp), zoom = 1.01f) { onSelect(option) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(label(option), color = Color.White, style = MaterialTheme.typography.bodyLarge)
                            subtitle?.invoke(option)?.let { Text(it, color = Color(0xFFA0A0A8), style = MaterialTheme.typography.bodyMedium) }
                        }
                        if (isSel) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    }
}

@Composable
fun InputDialog(
    title: String,
    hint: String,
    initial: String = "",
    confirm: String = "OK",
    message: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .widthIn(min = 320.dp, max = 560.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1E1E24))
                .padding(20.dp),
        ) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
            if (message != null) {
                Spacer(Modifier.size(8.dp))
                Text(message, color = Color(0xFFB8B8C0), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.size(14.dp))
            OutlinedTextField(
                value = text, onValueChange = { text = it }, singleLine = true,
                placeholder = { Text(hint) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(text.trim()) }),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.size(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AppButton("Cancel", onClick = onDismiss)
                Spacer(Modifier.width(12.dp))
                AppButton(confirm, primary = true) { onConfirm(text.trim()) }
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF1E1E24)).padding(20.dp),
        ) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.size(10.dp))
            Text(message, color = Color(0xFFB8B8C0), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.size(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AppButton("Cancel", onClick = onDismiss)
                Spacer(Modifier.width(12.dp))
                AppButton(confirm, primary = true, onClick = onConfirm)
            }
        }
    }
}
