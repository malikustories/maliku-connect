package com.minicoy.connect.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minicoy.connect.admin.data.Report
import kotlinx.coroutines.launch

private val typeNames = mapOf(
    "post" to "Post", "comment" to "Comment", "announcement" to "News", "directory" to "Directory",
    "message" to "Message", "profile" to "Profile", "business" to "Business", "business_item" to "Menu item",
    "offer" to "Offer", "poll" to "Poll", "classified" to "Listing",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(admin: AdminScope, refreshKey: Int, onOpenCount: (Int) -> Unit) {
    var showClosed by rememberSaveable { mutableStateOf(false) }
    var list by remember { mutableStateOf<List<Report>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<Report?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        runCatching { admin.repo.reports(showClosed) }
            .onSuccess { r -> list = r; error = null; onOpenCount(r.count { it.status == "open" }) }
            .onFailure { error = it.friendly() }
    }
    LaunchedEffect(showClosed, refreshKey) { list = null; load() }

    fun act(label: String, block: suspend () -> Unit) {
        scope.launch { runCatching { block() }.onSuccess { admin.toast(label); load() }.onFailure { admin.toast(it.friendly()) } }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text("Reports", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(16.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!showClosed, { showClosed = false }, { Text("Open") })
            FilterChip(showClosed, { showClosed = true }, { Text("All") })
        }
        PullToRefreshBox(refreshing, onRefresh = { scope.launch { refreshing = true; load(); refreshing = false } }, Modifier.fillMaxSize()) {
            val items = list
            when {
                items == null && error != null -> ErrorBox(error!!) { scope.launch { load() } }
                items == null -> Loading()
                items.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    item { EmptyState(Icons.Rounded.Flag, "No reports", "When members report a post, listing, message or person, it shows here.") }
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(items, key = { it.id }) { r ->
                        ReportCard(
                            r,
                            onDismiss = { act("Report dismissed") { admin.repo.resolve(r.id, "dismiss") } },
                            onRemove = { confirmRemove = r },
                            onSuspend = r.authorId?.takeIf { it != admin.repo.myId }?.let { id ->
                                {
                                    val s = r.authorSuspended == true
                                    act(if (s) "Account restored" else "Account suspended") { admin.repo.setSuspended(id, !s) }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    confirmRemove?.let { r ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("Remove this ${typeNames[r.targetType]?.lowercase() ?: "item"}?") },
            text = { Text("It is deleted for everyone and can't be brought back. Its photos are cleaned up from storage.") },
            confirmButton = { TextButton(onClick = { confirmRemove = null; act("Removed") { admin.repo.resolve(r.id, "remove") } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ReportCard(r: Report, onDismiss: () -> Unit, onRemove: () -> Unit, onSuspend: (() -> Unit)?) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(typeNames[r.targetType] ?: r.targetType)
                if (r.reportCount > 1) Chip("${r.reportCount} reports", MaterialTheme.colorScheme.secondary)
                if (r.status != "open") Chip(r.status.replaceFirstChar { it.uppercase() }, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                if (r.targetExists) r.preview?.takeIf { it.isNotBlank() } ?: "(no text)" else "(already deleted)",
                style = MaterialTheme.typography.bodyLarge, maxLines = 6, overflow = TextOverflow.Ellipsis,
            )
            Text("Reason: ${r.reason ?: "not given"}", style = MaterialTheme.typography.bodyMedium)
            Text(
                "By ${r.authorName ?: "?"}" + (if (r.authorSuspended == true) " (suspended)" else "") +
                    " · reported by ${r.reporterName ?: "?"} · ${r.createdAt.take(10)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (r.status == "open") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, Modifier.weight(1f)) { Text("Dismiss") }
                    if (r.targetExists && r.targetType != "profile") Button(
                        onClick = onRemove, Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text("Remove") }
                }
            }
            if (onSuspend != null) TextButton(onClick = onSuspend) {
                Text(if (r.authorSuspended == true) "Restore ${r.authorName ?: "account"}" else "Suspend ${r.authorName ?: "account"}")
            }
        }
    }
}
