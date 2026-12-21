package com.minicoy.connect.admin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.minicoy.connect.admin.data.Member
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val roles = listOf("member" to "Member", "moderator" to "Moderator (reviews reports in the main app)", "admin" to "Admin")

@Composable
fun UsersScreen(admin: AdminScope) {
    var query by rememberSaveable { mutableStateOf("") }
    var list by remember { mutableStateOf<List<Member>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<Member?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        runCatching { admin.repo.users(query) }.onSuccess { list = it; error = null }.onFailure { error = it.friendly() }
    }
    LaunchedEffect(query) { delay(300); load() }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text("Users", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(16.dp))
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Search name or @username") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true, shape = RoundedCornerShape(16.dp),
        )
        val items = list
        when {
            items == null && error != null -> ErrorBox(error!!) { scope.launch { load() } }
            items == null -> Loading()
            items.isEmpty() -> EmptyState(Icons.Rounded.Group, "No one found", "Try a different name.")
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("${items.size} shown, newest first", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(items, key = { it.id }) { m -> MemberRow(m) { if (m.id != admin.repo.myId) open = m else admin.toast("This is your own owner account") } }
            }
        }
    }

    open?.let { m ->
        var role by remember(m.id) { mutableStateOf(m.role) }
        var suspended by remember(m.id) { mutableStateOf(m.suspended) }
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(m.fullName ?: "Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        listOfNotNull(m.username?.let { "@$it" }, m.village, "${m.posts} posts", "joined ${m.createdAt.take(10)}").joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("Role", style = MaterialTheme.typography.labelLarge)
                    roles.forEach { (key, label) ->
                        Row(Modifier.fillMaxWidth().clickable { role = key }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(role == key, { role = key }); Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    // Only members can be suspended (the server refuses moderators and admins), so the switch follows the role.
                    val canSuspend = role == "member"
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = canSuspend) { suspended = !suspended },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Suspended", style = MaterialTheme.typography.labelLarge)
                            Text(
                                if (canSuspend) "Can't post, message or order" else "Only members can be suspended",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(suspended && canSuspend, { suspended = it }, enabled = canSuspend)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    open = null
                    scope.launch {
                        runCatching {
                            if (role != m.role) admin.repo.setRole(m.id, role)
                            val wantSuspended = suspended && role == "member"
                            if (wantSuspended != m.suspended && role == "member") admin.repo.setSuspended(m.id, wantSuspended)
                        }.onSuccess { admin.toast("Saved"); load() }.onFailure { admin.toast(it.friendly()) }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { open = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MemberRow(m: Member, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                if (m.avatarUrl != null) AsyncImage(m.avatarUrl, null, Modifier.size(44.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                else Text((m.fullName ?: "?").take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.fullName?.ifBlank { null } ?: "(no name yet)", style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(m.username?.let { "@$it" }, m.village).joinToString(" · ").ifBlank { "Setup not finished" },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (m.suspended) Chip("Suspended", MaterialTheme.colorScheme.error)
            else if (m.role != "member") Chip(m.role.replaceFirstChar { it.uppercase() })
        }
    }
}
