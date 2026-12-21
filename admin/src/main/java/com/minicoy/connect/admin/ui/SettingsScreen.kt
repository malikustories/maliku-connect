package com.minicoy.connect.admin.ui

import androidx.compose.foundation.clickable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.minicoy.connect.admin.BuildConfig
import com.minicoy.connect.admin.data.AppConfig
import com.minicoy.connect.admin.data.Broadcast
import com.minicoy.connect.admin.data.featureOn
import com.minicoy.connect.admin.data.withFeature
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(admin: AdminScope, onSignOut: () -> Unit) {
    var original by remember { mutableStateOf<AppConfig?>(null) }
    var c by remember { mutableStateOf<AppConfig?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf<List<Broadcast>>(emptyList()) }
    var confirmBroadcast by remember { mutableStateOf(false) }
    var bTitle by remember { mutableStateOf("") }
    var bBody by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        runCatching { admin.repo.config() }.onSuccess { original = it; c = it; error = null }.onFailure { error = it.friendly() }
        runCatching { admin.repo.broadcasts() }.onSuccess { sent = it }
    }
    LaunchedEffect(Unit) { load() }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
        val cfg = c
        when {
            cfg == null && error != null -> ErrorBox(error!!) { scope.launch { load() } }
            cfg == null -> Loading()
            else -> {
                Group("Update notice", "Change these after you upload the new APK to GitHub Releases.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField("Latest version code", cfg.latestVersionCode, Modifier.weight(1f)) { c = cfg.copy(latestVersionCode = it) }
                        Field("Version name", cfg.latestVersionName, Modifier.weight(1f)) { c = cfg.copy(latestVersionName = it) }
                    }
                    Field("What's new", cfg.releaseNotes.orEmpty(), minLines = 2) { c = cfg.copy(releaseNotes = it) }
                    NumberField("Required version (older apps are blocked)", cfg.minVersionCode) { c = cfg.copy(minVersionCode = it) }
                    Text("Only raise the required version for a serious bug.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Group("Home banner", "Shown to everyone on Home. Leave empty for no banner.") {
                    Field("Banner text (up to 200 characters)", cfg.bannerText.orEmpty(), minLines = 2, max = 200) { c = cfg.copy(bannerText = it) }
                    Field("Link (optional)", cfg.bannerLink.orEmpty()) { c = cfg.copy(bannerLink = it) }
                }
                Group("Maintenance", "When on, everyone except admins sees \"Back soon\" with your message.") {
                    val on = cfg.maintenanceMessage != null
                    SwitchRow("Maintenance mode", on) { c = cfg.copy(maintenanceMessage = if (it) "We're making some improvements. Please check back soon." else null) }
                    if (on) Field("Message", cfg.maintenanceMessage.orEmpty(), minLines = 2, max = 300) { c = cfg.copy(maintenanceMessage = it) }
                }
                Group("Features", null) {
                    SwitchRow("Food orders", cfg.features.featureOn("orders")) { c = cfg.copy(features = cfg.features.withFeature("orders", it)) }
                }
                val changed = cfg != original
                Button(
                    onClick = {
                        saving = true
                        scope.launch {
                            runCatching { admin.repo.saveConfig(cfg) }
                                .onSuccess { admin.toast("Saved. Phones pick it up next time the app opens."); load() }
                                .onFailure { admin.toast(it.friendly()) }
                            saving = false
                        }
                    },
                    enabled = changed && !saving, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                ) { Text(if (changed) "Save changes" else "No changes") }
            }
        }

        UsefulNumbersGroup(admin)

        Group("Announce to everyone", "Sends a notification to every phone with the app. Use it rarely.") {
            Field("Title (up to 60)", bTitle, max = 60) { bTitle = it }
            Field("Message (up to 200)", bBody, minLines = 2, max = 200) { bBody = it }
            Button(onClick = { confirmBroadcast = true }, enabled = bTitle.isNotBlank() && bBody.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text("Send to everyone")
            }
            if (sent.isNotEmpty()) {
                Text("Sent before", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                sent.take(5).forEach {
                    Text("${it.createdAt.take(10)} · ${it.title}: ${it.body}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
        Text("Minicoy Admin ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(24.dp))
    }

    if (confirmBroadcast) AlertDialog(
        onDismissRequest = { confirmBroadcast = false },
        title = { Text("Send to every phone?") },
        text = { Text("\"${bTitle.trim()}\"\n${bBody.trim()}\n\nThis can't be unsent.") },
        confirmButton = {
            TextButton(onClick = {
                confirmBroadcast = false
                scope.launch {
                    runCatching { admin.repo.broadcast(bTitle, bBody) }
                        .onSuccess { admin.toast("Sent"); bTitle = ""; bBody = ""; load() }
                        .onFailure { admin.toast(it.friendly()) }
                }
            }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = { confirmBroadcast = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Group(title: String, hint: String?, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            content()
        }
    }
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), minLines: Int = 1, max: Int = 500, onChange: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= max) onChange(it) }, modifier, label = { Text(label) }, minLines = minLines, shape = RoundedCornerShape(14.dp))
}

@Composable
private fun NumberField(label: String, value: Int, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        text, { t -> if (t.length <= 6 && t.all(Char::isDigit)) { text = t; t.toIntOrNull()?.let(onChange) } }, modifier,
        label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row toggles, not only the small switch.
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked, onChange)
    }
}
