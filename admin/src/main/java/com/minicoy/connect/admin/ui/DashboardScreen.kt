package com.minicoy.connect.admin.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.minicoy.connect.admin.data.Count
import com.minicoy.connect.admin.data.Dashboard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(admin: AdminScope, refreshKey: Int, onCounts: (pending: Int, reports: Int) -> Unit) {
    var data by remember { mutableStateOf<Dashboard?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    suspend fun load() {
        runCatching { admin.repo.dashboard() }
            .onSuccess { data = it; error = null; onCounts(it.businessesPending, it.reportsOpen) }
            .onFailure { error = it.friendly() }
    }
    LaunchedEffect(refreshKey) { load() }

    PullToRefreshBox(refreshing, onRefresh = { scope.launch { refreshing = true; load(); refreshing = false } }, Modifier.fillMaxSize()) {
        val d = data
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Dashboard", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
            when {
                d == null && error != null -> ErrorBox(error!!) { scope.launch { load() } }
                d == null -> Box(Modifier.fillMaxWidth().height(300.dp)) { Loading() }
                else -> DashboardBody(d, admin)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DashboardBody(d: Dashboard, admin: AdminScope) {
    // Needs attention first.
    if (d.businessesPending > 0 || d.reportsOpen > 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("To approve", d.businessesPending, Modifier.weight(1f).clickable { admin.goTo(1) }, "Tap to review", alert = d.businessesPending > 0, icon = Icons.Rounded.Storefront)
            StatCard("Open reports", d.reportsOpen, Modifier.weight(1f).clickable { admin.goTo(2) }, "Tap to review", alert = d.reportsOpen > 0, icon = Icons.Rounded.Flag)
        }
    }

    SectionTitle("Main app installs")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard("Total installs", d.installsTotal, Modifier.weight(1f), icon = Icons.Rounded.PhoneAndroid)
        StatCard("Active today", d.activeToday, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard("Active 7 days", d.active7d, Modifier.weight(1f))
        StatCard("Active 30 days", d.active30d, Modifier.weight(1f))
    }
    ChartCard("Active phones, last 14 days") { DayBars(d.installsByDay) }
    if (d.versions.isNotEmpty()) ChartCard("App versions in use (30 days)") { ShareBars(d.versions.map { (it.version ?: "?") to it.count }) }

    SectionTitle("Members")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard("Accounts", d.usersTotal, Modifier.weight(1f), "+${d.usersNew7d} this week", icon = Icons.Rounded.Group)
        StatCard("Online 24 h", d.usersOnline24h, Modifier.weight(1f), if (d.usersSuspended > 0) "${d.usersSuspended} suspended" else null)
    }
    if (d.byVillage.isNotEmpty()) ChartCard("Members by village") { ShareBars(d.byVillage.map { (it.village ?: "?") to it.count }) }

    SectionTitle("Activity")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard("Posts", d.postsTotal, Modifier.weight(1f), "+${d.posts7d} this week")
        StatCard("Messages 7 d", d.messages7d, Modifier.weight(1f), icon = Icons.Rounded.ChatBubbleOutline)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard("Food orders", d.ordersTotal, Modifier.weight(1f), "+${d.orders7d} this week", icon = Icons.Rounded.ReceiptLong)
        StatCard("Businesses live", d.businessesApproved, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard("Market listings", d.listingsActive, Modifier.weight(1f))
        StatCard("Phones with alerts", d.pushDevices, Modifier.weight(1f))
    }
    Text(
        "Installs are counted anonymously from version 1.14.0 of the main app. Older versions don't report.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

/** 14 daily bars with first/last day labels. */
@Composable
private fun DayBars(days: List<Count>) {
    val max = (days.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    val bar = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        if (days.isEmpty()) return@Canvas
        val gap = 6.dp.toPx()
        val w = (size.width - gap * (days.size - 1)) / days.size
        days.forEachIndexed { i, c ->
            val x = i * (w + gap)
            drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(6.dp.toPx()))
            val h = size.height * c.count / max
            if (h > 0) drawRoundRect(bar, Offset(x, size.height - h), Size(w, h), CornerRadius(6.dp.toPx()))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text(days.firstOrNull()?.day?.takeLast(5) ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text("Today: ${days.lastOrNull()?.count ?: 0}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

/** Horizontal share bars (label, count). */
@Composable
private fun ShareBars(rows: List<Pair<String, Int>>) {
    val total = rows.sumOf { it.second }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.take(12).forEach { (label, n) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("$n", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(4.dp))
                    Text("· ${n * 100 / total}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LinearProgressIndicator(
                    progress = { n.toFloat() / total }, modifier = Modifier.fillMaxWidth().height(6.dp),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {},
                )
            }
        }
    }
}
