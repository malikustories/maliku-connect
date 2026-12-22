package com.minicoy.connect.ui.market

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import com.minicoy.connect.ui.components.AlertDialog
import com.minicoy.connect.ui.components.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import com.minicoy.connect.ui.components.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.model.Order
import com.minicoy.connect.data.model.OrderStatus
import com.minicoy.connect.data.model.rupees
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.EmptyState
import com.minicoy.connect.ui.components.PrimaryButton
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.components.timeAgo
import com.minicoy.connect.ui.directory.dial
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.social.SubScreen

// ====================================================================== one order

@Composable
fun OrderScreen(orderId: String, onBack: () -> Unit, onOpenBusiness: (String) -> Unit) {
    val container = appContainer()
    val vm: OrderViewModel = viewModel(key = "order-$orderId") { OrderViewModel(orderId, container.marketRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var rejecting by remember { mutableStateOf(false) }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    SubScreen("Order", onBack) {
        val o = s.order
        when {
            o == null && s.loading -> SkeletonCards(2, Modifier.padding(top = 8.dp))
            o == null -> EmptyState("Order not found", "It may have been removed with the restaurant.", thing = com.minicoy.connect.ui.three.Thing.Chest, icon = LineIcons.Store)
            else -> {
                val mineAsOwner = o.business?.ownerId == vm.myId
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().islandCard(elevation = 8.dp).background(MaterialTheme.colorScheme.surface).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatusPill(o.state)
                            Text(
                                when (o.state) {
                                    OrderStatus.Placed -> if (mineAsOwner) "New order: accept or reject it." else "Sent. Waiting for ${o.business?.name ?: "the restaurant"} to accept."
                                    OrderStatus.Accepted -> if (mineAsOwner) "Mark it ready when it's packed." else "Accepted. They're preparing it."
                                    OrderStatus.Ready -> if (mineAsOwner) "Waiting for the customer to collect." else "Ready! Go collect it and pay ${rupees(o.total)} in cash."
                                    OrderStatus.Collected -> "Collected. Enjoy your meal!"
                                    OrderStatus.Rejected -> "The restaurant couldn't take this order." + (o.rejectReason?.let { "\n“$it”" } ?: "")
                                    OrderStatus.Cancelled -> "This order was cancelled."
                                },
                                style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            if (o.state.open) {
                                Text("Pickup code", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(o.code, fontSize = 40.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 8.sp, color = MaterialTheme.colorScheme.primary)
                                Text(if (mineAsOwner) "Ask the customer for this code." else "Show this code at the counter.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Timeline(o)
                        }
                    }
                    item {
                        Column(
                            Modifier.fillMaxWidth().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                if (mineAsOwner) "From ${o.customer?.fullName ?: "a customer"}" + (o.customer?.username?.let { " (@$it)" } ?: "")
                                else o.business?.name ?: "Restaurant",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = if (!mineAsOwner && o.business != null) Modifier.clickable { onOpenBusiness(o.businessId) } else Modifier,
                            )
                            Text(timeAgo(o.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            o.items.forEach { l ->
                                Row { Text("${l.qty} × ${l.name}", modifier = Modifier.weight(1f)); Text(rupees(l.price * l.qty)) }
                            }
                            HorizontalDivider()
                            Row { Text("Total (cash at pickup)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)); Text(rupees(o.total), style = MaterialTheme.typography.titleMedium) }
                            o.note?.let { Text("Note: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (mineAsOwner) OwnerActions(o, s.busy, onStatus = { vm.setStatus(it) }, onReject = { rejecting = true })
                            else {
                                o.business?.phone?.let { p -> FilledTonalButton(onClick = { dial(context, p) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Call, null); Spacer(Modifier.width(8.dp)); Text("Call the restaurant") } }
                                if (o.state == OrderStatus.Placed) OutlinedButton(onClick = { vm.setStatus("cancelled") }, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) {
                                    Text("Cancel order", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (rejecting) RejectDialog(onDismiss = { rejecting = false }, onReject = { r -> rejecting = false; vm.setStatus("rejected", r) })
}

@Composable
private fun Timeline(o: Order) {
    val steps = listOf(OrderStatus.Placed, OrderStatus.Accepted, OrderStatus.Ready, OrderStatus.Collected)
    if (!o.state.open && o.state != OrderStatus.Collected) return
    val reached = steps.indexOf(o.state)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        steps.forEachIndexed { i, st ->
            val done = i <= reached
            val c by animateColorAsState(if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, label = "step")
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                    if (done) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    when (st) { OrderStatus.Placed -> "Sent"; OrderStatus.Accepted -> "Accepted"; OrderStatus.Ready -> "Ready"; else -> "Collected" },
                    style = MaterialTheme.typography.labelSmall, color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OwnerActions(o: Order, busy: Boolean, onStatus: (String) -> Unit, onReject: () -> Unit) {
    when (o.state) {
        OrderStatus.Placed -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onReject, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Reject", color = MaterialTheme.colorScheme.error) }
            Button(onClick = { onStatus("accepted") }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Accept") }
        }
        OrderStatus.Accepted -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onReject, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Can't make it", color = MaterialTheme.colorScheme.error) }
            Button(onClick = { onStatus("ready") }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Ready to collect") }
        }
        OrderStatus.Ready -> PrimaryButton("Collected and paid", { onStatus("collected") }, enabled = !busy)
        else -> Unit
    }
}

@Composable
private fun RejectDialog(onDismiss: () -> Unit, onReject: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    val quick = listOf("Sold out", "Closed now", "Too busy right now")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reject this order?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tell the customer why (optional).")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    quick.forEach { q -> Text(q, style = MaterialTheme.typography.labelMedium, modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { reason = q }.padding(horizontal = 10.dp, vertical = 6.dp)) }
                }
                OutlinedTextField(reason, { reason = it.take(200) }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
            }
        },
        confirmButton = { TextButton(onClick = { onReject(reason) }) { Text("Reject", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Back") } },
    )
}

// ====================================================================== lists

@Composable
private fun OrderCard(o: Order, forOwner: Boolean, busy: Boolean, onOpen: () -> Unit, onStatus: (String) -> Unit, onReject: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().pressScale(0.98f).islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onOpen).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (forOwner) o.customer?.fullName ?: "Customer" else o.business?.name ?: "Restaurant",
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            )
            StatusPill(o.state)
        }
        Text(o.items.joinToString(", ") { "${it.qty}× ${it.name}" }, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
        Row {
            Text("${rupees(o.total)} · ${timeAgo(o.createdAt)}" + if (o.state.open) " · code ${o.code}" else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        o.note?.let { Text("“$it”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (forOwner) OwnerActions(o, busy, onStatus, onReject)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyOrdersScreen(onBack: () -> Unit, onOpenOrder: (String) -> Unit) {
    val container = appContainer()
    val vm: OrderListViewModel = viewModel(key = "my-orders") { OrderListViewModel(null, container.marketRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    SubScreen("My orders", onBack) {
        PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = { vm.load(true) }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    s.loading -> item { SkeletonCards(2) }
                    s.orders.isEmpty() -> item { EmptyState("No orders yet", "Order food from a restaurant in the Market tab, then collect it and pay cash.", thing = com.minicoy.connect.ui.three.Thing.Fish, icon = LineIcons.Store) }
                    else -> items(s.orders, key = { it.id }) { o -> OrderCard(o, false, false, { onOpenOrder(o.id) }, {}, {}) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessOrdersScreen(businessId: String, onBack: () -> Unit, onOpenOrder: (String) -> Unit) {
    val container = appContainer()
    val vm: OrderListViewModel = viewModel(key = "biz-orders-$businessId") { OrderListViewModel(businessId, container.marketRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var rejecting by remember { mutableStateOf<Order?>(null) }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    val groups = listOf(
        "New" to s.orders.filter { it.state == OrderStatus.Placed },
        "Preparing" to s.orders.filter { it.state == OrderStatus.Accepted || it.state == OrderStatus.Ready },
        "Done" to s.orders.filter { !it.state.open },
    )
    SubScreen("Orders", onBack) {
        Column(Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                groups.forEachIndexed { i, (label, list) ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(if (i < 2 && list.isNotEmpty()) "$label (${list.size})" else label) })
                }
            }
            PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = { vm.load(true) }, modifier = Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val list = groups[tab].second
                    when {
                        s.loading -> item { SkeletonCards(2) }
                        list.isEmpty() -> item {
                            EmptyState(
                                when (tab) { 0 -> "No new orders"; 1 -> "Nothing cooking"; else -> "No finished orders yet" },
                                when (tab) { 0 -> "New orders appear here straight away while this screen is open."; 1 -> "Accepted orders wait here until they're collected."; else -> "Collected, rejected and cancelled orders are kept for 180 days." },
                                icon = LineIcons.Store,
                            )
                        }
                        else -> items(list, key = { it.id }) { o ->
                            OrderCard(o, true, o.id in s.busy, { onOpenOrder(o.id) }, { st -> vm.setStatus(o, st) }, { rejecting = o })
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    rejecting?.let { o -> RejectDialog(onDismiss = { rejecting = null }, onReject = { r -> rejecting = null; vm.setStatus(o, "rejected", r) }) }
}

@Composable
fun MyBusinessScreen(onBack: () -> Unit, onOpenBusiness: (String) -> Unit, onAdd: () -> Unit) {
    val container = appContainer()
    val vm: MyBusinessViewModel = viewModel { MyBusinessViewModel(container.marketRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    SubScreen("My business", onBack, trailing = { TextButton(onClick = onAdd) { Text("Add") } }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                s.loading -> item { SkeletonCards(2) }
                s.businesses.isEmpty() -> item {
                    EmptyState("Put your business on Maliku", "Add your restaurant, shop or market: menu or products with prices, offers, and pickup orders.", thing = com.minicoy.connect.ui.three.Thing.Shop,
                        icon = LineIcons.Store, ctaLabel = "Add your business", onCta = onAdd)
                }
                else -> items(s.businesses, key = { it.id }) { b -> BusinessRow(b, badge = s.waiting[b.id] ?: 0) { onOpenBusiness(b.id) } }
            }
        }
    }
}

