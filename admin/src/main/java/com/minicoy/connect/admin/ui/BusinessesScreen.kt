package com.minicoy.connect.admin.ui

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import com.minicoy.connect.admin.data.Business
import kotlinx.coroutines.launch

private val statuses = listOf("pending" to "Waiting", "approved" to "Live", "rejected" to "Rejected")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessesScreen(admin: AdminScope, refreshKey: Int, onPendingCount: (Int) -> Unit) {
    var status by rememberSaveable { mutableStateOf("pending") }
    var list by remember { mutableStateOf<List<Business>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var rejecting by remember { mutableStateOf<Business?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        runCatching { admin.repo.businesses(status) }
            .onSuccess { list = it; error = null; if (status == "pending") onPendingCount(it.size) }
            .onFailure { error = it.friendly() }
    }
    LaunchedEffect(status, refreshKey) { list = null; load() }

    fun act(label: String, block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }.onSuccess { admin.toast(label); load() }.onFailure { admin.toast(it.friendly()) }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text("Business approvals", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(16.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            statuses.forEach { (key, label) -> FilterChip(status == key, { status = key }, { Text(label) }) }
        }
        PullToRefreshBox(refreshing, onRefresh = { scope.launch { refreshing = true; load(); refreshing = false } }, Modifier.fillMaxSize()) {
            val items = list
            when {
                items == null && error != null -> ErrorBox(error!!) { scope.launch { load() } }
                items == null -> Loading()
                items.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        EmptyState(
                            Icons.Rounded.Storefront,
                            if (status == "pending") "Nothing to approve" else "None here",
                            if (status == "pending") "New businesses appear here, and you get a notification when one is added."
                            else "Businesses you ${if (status == "approved") "approve" else "reject"} show up here.",
                        )
                    }
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(items, key = { it.id }) { b ->
                        BusinessCard(
                            b,
                            onApprove = { act("${b.name} is live") { admin.repo.review(b.id, true, null) } },
                            onReject = { rejecting = b },
                            onVerify = { act(if (b.verified) "Verified tick removed" else "Marked as verified") { admin.repo.setVerified(b.id, !b.verified) } },
                        )
                    }
                }
            }
        }
    }

    rejecting?.let { b ->
        var note by remember(b.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejecting = null },
            title = { Text(if (b.status == "approved") "Take down ${b.name}?" else "Reject ${b.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("The owner is told the reason and can fix it and send it again.")
                    OutlinedTextField(note, { if (it.length <= 200) note = it }, Modifier.fillMaxWidth(), label = { Text("Reason (shown to the owner)") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(onClick = { rejecting = null; act(if (b.status == "approved") "${b.name} taken down" else "${b.name} rejected") { admin.repo.review(b.id, false, note) } }) { Text(if (b.status == "approved") "Take down" else "Reject") }
            },
            dismissButton = { TextButton(onClick = { rejecting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BusinessCard(b: Business, onApprove: () -> Unit, onReject: () -> Unit, onVerify: () -> Unit) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        if (b.photos.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, top = 12.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                b.photos.forEach { url ->
                    AsyncImage(url, null, Modifier.size(140.dp, 100.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f, fill = false))
                if (b.verified) { Spacer(Modifier.width(6.dp)); Icon(Icons.Rounded.Verified, "Verified", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(b.kind.replaceFirstChar { it.uppercase() })
                b.village?.let { Chip(it, MaterialTheme.colorScheme.secondary) }
            }
            b.about?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(
                "Added by ${b.owner?.fullName ?: "?"}" + (b.owner?.username?.let { " (@$it)" } ?: "") + " · " + b.createdAt.take(10),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            b.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$phone".toUri())) } }, contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.Rounded.Call, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Call $phone")
                }
            }
            b.reviewNote?.let { Text("Reason given: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (b.status != "approved") Button(onClick = onApprove, Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(6.dp)); Text("Approve")
                }
                if (b.status != "rejected") OutlinedButton(onClick = onReject, Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Icon(Icons.Rounded.Close, null); Spacer(Modifier.width(6.dp)); Text(if (b.status == "approved") "Take down" else "Reject")
                }
            }
            if (b.status == "approved") TextButton(onClick = onVerify) {
                Icon(Icons.Rounded.Verified, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text(if (b.verified) "Remove verified tick" else "Give verified tick")
            }
        }
    }
}
