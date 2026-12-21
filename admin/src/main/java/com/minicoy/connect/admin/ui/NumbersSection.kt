package com.minicoy.connect.admin.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.minicoy.connect.admin.data.NumberCategories
import com.minicoy.connect.admin.data.UsefulNumber
import kotlinx.coroutines.launch

private val PhonePattern = Regex("^[0-9+ -]{3,20}$")

/** Settings card for the Emergency & useful numbers list. Changes show in the main app straight away. */
@Composable
fun UsefulNumbersGroup(admin: AdminScope) {
    var numbers by remember { mutableStateOf<List<UsefulNumber>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<UsefulNumber?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        runCatching { admin.repo.usefulNumbers() }.onSuccess { numbers = it; error = null }.onFailure { error = it.friendly() }
    }
    LaunchedEffect(Unit) { load() }

    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Emergency & useful numbers", style = MaterialTheme.typography.titleMedium)
            Text(
                "Shown to everyone under Island › Emergency & numbers, and saved on phones for offline use. Check each number before adding it.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val list = numbers
            when {
                list == null && error != null -> ErrorBox(error!!) { scope.launch { load() } }
                list == null -> Loading()
                list.isEmpty() -> Text("No numbers yet.", style = MaterialTheme.typography.bodyMedium)
                else -> NumberCategories.forEach { (key, label) ->
                    val group = list.filter { it.category == key }
                    if (group.isNotEmpty()) {
                        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                        group.forEach { n ->
                            Column(Modifier.fillMaxWidth().clickable { editing = n }.padding(vertical = 6.dp)) {
                                Text(n.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    listOfNotNull(n.phone, n.village, n.note?.takeIf { it.isNotBlank() }).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
            OutlinedButton(onClick = { editing = UsefulNumber() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, null); Text("Add number", Modifier.padding(start = 6.dp))
            }
        }
    }

    editing?.let { start ->
        NumberDialog(
            start = start,
            onDismiss = { editing = null },
            onSave = { n ->
                scope.launch {
                    runCatching { admin.repo.saveNumber(n) }
                        .onSuccess { admin.toast(if (n.id == null) "Number added" else "Number saved"); editing = null; load() }
                        .onFailure { admin.toast(it.friendly()) }
                }
            },
            onDelete = start.id?.let { id ->
                {
                    scope.launch {
                        runCatching { admin.repo.deleteNumber(id) }
                            .onSuccess { admin.toast("Number deleted"); editing = null; load() }
                            .onFailure { admin.toast(it.friendly()) }
                    }
                }
            },
        )
    }
}

@Composable
private fun NumberDialog(start: UsefulNumber, onDismiss: () -> Unit, onSave: (UsefulNumber) -> Unit, onDelete: (() -> Unit)?) {
    var n by remember(start) { mutableStateOf(start) }
    var sortText by remember(start) { mutableStateOf(start.sort.toString()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val nameOk = n.name.trim().length in 2..80
    val phoneOk = PhonePattern.matches(n.phone.trim())

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${start.name}?") },
            text = { Text("It disappears from everyone's list.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (start.id == null) "Add number" else "Edit number") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumberCategories.forEach { (key, label) ->
                        FilterChip(selected = n.category == key, onClick = { n = n.copy(category = key) }, label = { Text(label) })
                    }
                }
                OutlinedTextField(n.name, { if (it.length <= 80) n = n.copy(name = it) }, Modifier.fillMaxWidth(),
                    label = { Text("Name, e.g. Kudehi auto stand") }, singleLine = true, isError = n.name.isNotEmpty() && !nameOk)
                OutlinedTextField(n.phone, { if (it.length <= 20) n = n.copy(phone = it) }, Modifier.fillMaxWidth(),
                    label = { Text("Phone") }, singleLine = true, isError = n.phone.isNotEmpty() && !phoneOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                OutlinedTextField(n.village.orEmpty(), { if (it.length <= 40) n = n.copy(village = it) }, Modifier.fillMaxWidth(),
                    label = { Text("Village (optional)") }, singleLine = true)
                OutlinedTextField(n.note.orEmpty(), { if (it.length <= 160) n = n.copy(note = it) }, Modifier.fillMaxWidth(),
                    label = { Text("Note (optional), e.g. open 24 hours") }, minLines = 2)
                OutlinedTextField(sortText, { t -> if (t.length <= 4 && t.all(Char::isDigit)) { sortText = t; n = n.copy(sort = t.toIntOrNull() ?: 100) } },
                    Modifier.fillMaxWidth(), label = { Text("Order (smaller shows first)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (onDelete != null) TextButton(onClick = { confirmDelete = true }) {
                    Text("Delete this number", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(n) }, enabled = nameOk && phoneOk) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
