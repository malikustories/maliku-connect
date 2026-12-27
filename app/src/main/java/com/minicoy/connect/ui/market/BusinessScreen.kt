package com.minicoy.connect.ui.market

import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.directory.WhatsAppGreen
import com.minicoy.connect.R
import androidx.compose.ui.res.painterResource
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ShoppingBag
import com.minicoy.connect.ui.components.AlertDialog
import com.minicoy.connect.ui.components.Button
import com.minicoy.connect.ui.components.DropdownMenu
import com.minicoy.connect.ui.components.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import com.minicoy.connect.ui.components.FilledTonalButton
import com.minicoy.connect.ui.components.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.ModalBottomSheet
import com.minicoy.connect.ui.components.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.minicoy.connect.ui.components.Switch
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.minicoy.connect.data.model.BusinessItem
import com.minicoy.connect.data.model.Offer
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.model.rupees
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.EmptyState
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.PrimaryButton
import com.minicoy.connect.ui.directory.dial
import com.minicoy.connect.ui.directory.openWhatsApp
import com.minicoy.connect.ui.feed.ReportDialog
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.motion.riseIn

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BusinessScreen(
    businessId: String,
    me: Profile,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAddItem: () -> Unit,
    onEditItem: (String) -> Unit,
    onAddOffer: () -> Unit,
    onEditOffer: (String) -> Unit,
    onOrders: () -> Unit,
    onOpenOrder: (String) -> Unit,
    onOpenOwner: (String) -> Unit,
) {
    val container = appContainer()
    val vm: BusinessViewModel = viewModel(key = "biz-$businessId") { BusinessViewModel(businessId, container.marketRepository, container.offlineCache) }
    val s by vm.state.collectAsStateWithLifecycle()
    // Reload when the person comes back to the app (e.g. after approval), but not on first show: init already loaded.
    var resumedOnce by remember { mutableStateOf(false) }
    LifecycleResumeEffect(businessId) {
        if (resumedOnce) vm.load() else resumedOnce = true
        onPauseOrDispose { }
    }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf(false) }
    var reportBiz by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var openItem by remember { mutableStateOf<BusinessItem?>(null) }
    var openOffer by remember { mutableStateOf<Offer?>(null) }
    var checkout by remember { mutableStateOf(false) }

    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    LaunchedEffect(s.gone) { if (s.gone) onBack() }
    LaunchedEffect(s.placedOrderId) { s.placedOrderId?.let { checkout = false; vm.orderOpened(); onOpenOrder(it) } }

    val b = s.business
    val owner = b != null && b.ownerId == me.id
    val ordersOn = com.minicoy.connect.ui.appContainer().appConfig.config.collectAsStateWithLifecycle().value.featureOn("orders")
    val canOrder = b != null && b.isRestaurant && b.acceptsOrders && !owner && ordersOn

    Box(Modifier.fillMaxSize().islandPage()) {
        when {
            b == null && s.loading -> Column(Modifier.statusBarsPadding().padding(top = 64.dp)) { SkeletonCards(3) }
            b == null -> Column(Modifier.statusBarsPadding().padding(24.dp)) { ErrorBanner("This business is no longer on Minicoy Connect.") }
            else -> PullToRefreshBox(isRefreshing = false, onRefresh = vm::load, modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
                    // ---------------------------------------------------------- photos
                    item("photos") {
                        val pager = rememberPagerState { b.photos.size.coerceAtLeast(1) }
                        Box(Modifier.fillMaxWidth().height(260.dp)) {
                            if (b.photos.isEmpty()) MarketPhoto(null, b.type, Modifier.fillMaxSize(), iconSize = 56)
                            else HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                                AsyncImage(b.photos[i], null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            if (b.photos.size > 1) Row(Modifier.align(Alignment.BottomCenter).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(b.photos.size) { i ->
                                    Box(Modifier.size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.6f)))
                                }
                            }
                        }
                    }
                    if (s.offline) item("offline") { com.minicoy.connect.ui.components.OfflineBanner(Modifier.padding(top = 12.dp)) }
                    // ---------------------------------------------------------- about
                    item("about") {
                        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(b.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f, fill = false).riseIn(0))
                                if (b.verified) { Spacer(Modifier.width(6.dp)); VerifiedTick() }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(listOfNotNull(b.type.label, b.village).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                OpenChip(b.isOpen())
                            }
                            // Only the owner (and staff) can see a business before it is approved.
                            if (b.status != "approved") {
                                Text(
                                    if (b.status == "pending") "Waiting for approval. Only you can see it until the Minicoy Connect team approves it, usually within a day."
                                    else "Not approved" + (b.reviewNote?.trim()?.let { ": " + it.trimEnd('.', '!') + "." } ?: ".") + " Edit it to send it again.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (b.status == "pending") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                                )
                            }
                            b.hoursLabel()?.let {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            b.about?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            b.owner?.let { o ->
                                Text(
                                    "Run by ${o.fullName}" + (o.username?.let { " (@$it)" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { onOpenOwner(b.ownerId) },
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                b.phone?.let { FilledTonalButton(onClick = { dial(context, it) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) { Icon(Icons.Rounded.Call, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Call", maxLines = 1) } }
                                (b.whatsapp ?: b.phone)?.let { FilledTonalButton(onClick = { openWhatsApp(context, it) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) { Icon(painterResource(R.drawable.ic_whatsapp), "WhatsApp", Modifier.size(26.dp), tint = WhatsAppGreen) } }
                            }
                            if (owner) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.Edit, null); Spacer(Modifier.width(8.dp)); Text("Edit") }
                                    if (b.isRestaurant) Button(onClick = onOrders, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.ReceiptLong, null); Spacer(Modifier.width(8.dp)); Text("Orders") }
                                }
                                if (b.isRestaurant) Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Taking orders", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            when {
                                                !ordersOn -> "App orders are switched off for everyone for now. Customers can still call you."
                                                b.acceptsOrders -> "Customers can order for pickup"
                                                else -> "Paused: customers can only see the menu"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (ordersOn) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                        )
                                    }
                                    Switch(b.acceptsOrders, vm::setAcceptsOrders)
                                }
                            } else if (b.isRestaurant && !ordersOn) {
                                Text(
                                    "App orders are switched off for now. You can still call them.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                                )
                            } else if (b.isRestaurant && !b.acceptsOrders) {
                                Text(
                                    "Not taking app orders right now. You can still call them.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                                )
                            } else if (b.isRestaurant) {
                                Text(
                                    "Order here, collect at the restaurant, pay cash when you pick up.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    // ---------------------------------------------------------- offers
                    if (s.offers.isNotEmpty() || owner) item("offers-h") {
                        SectionHead("Offers", if (owner) "Add offer" else null, onAddOffer)
                    }
                    items(s.offers, key = { "o-" + it.id }) { o ->
                        OfferCard(o, onClick = { openOffer = o }, wide = true, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    }
                    // ---------------------------------------------------------- menu / products
                    item("items-h") {
                        SectionHead(if (b.isRestaurant) "Menu" else "Products", if (owner) "Add item" else null, onAddItem)
                    }
                    if (s.items.isEmpty()) item("items-empty") {
                        EmptyState(
                            if (owner) "Add your first item" else "Nothing listed yet",
                            if (owner) (if (b.isRestaurant) "Add dishes with a price and photo. Group them into sections like Breakfast or Drinks." else "Add products with prices so people know what you have.")
                            else "Call or WhatsApp to ask what's available.",
                            icon = LineIcons.Store,
                            ctaLabel = if (owner) "Add item" else null, onCta = onAddItem,
                        )
                    }
                    s.sections.forEach { (section, list) ->
                        if (s.sections.size > 1) item("sec-$section") {
                            Text(section, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp))
                        }
                        items(list, key = { "i-" + it.id }) { item ->
                            ItemRow(
                                item, s.cart[item.id] ?: 0, canOrder,
                                onAdd = { vm.add(item) }, onRemove = { vm.remove(item) },
                                onClick = { openItem = item },
                            )
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------------------ top bar over the photo
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = onBack, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.Black.copy(alpha = 0.35f), contentColor = Color.White)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            Spacer(Modifier.weight(1f))
            if (b != null) Box {
                FilledTonalIconButton(onClick = { menu = true }, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.Black.copy(alpha = 0.35f), contentColor = Color.White)) {
                    Icon(Icons.Rounded.MoreVert, "More")
                }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Share") }, onClick = {
                        menu = false
                        val text = buildString {
                            append(b.name); b.village?.let { append(" · $it") }; append("\n")
                            b.hoursLabel()?.let { append(it).append("\n") }
                            b.phone?.let { append("Phone: $it\n") }
                            append("On Minicoy Connect")
                        }
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share"))
                    })
                    if (me.isStaff) DropdownMenuItem(text = { Text(if (b.verified) "Remove verified tick" else "Mark as verified") }, onClick = { menu = false; vm.setVerified(!b.verified) })
                    if (owner || me.isStaff) DropdownMenuItem(text = { Text("Delete business", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; confirmDelete = true })
                    if (!owner) DropdownMenuItem(text = { Text("Report") }, onClick = { menu = false; reportBiz = true })
                }
            }
        }

        // ------------------------------------------------------------------ cart bar
        AnimatedVisibility(
            visible = s.cartCount > 0,
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.primary).clickable { checkout = true }
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ShoppingBag, null, tint = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(12.dp))
                Text("${s.cartCount} item${if (s.cartCount == 1) "" else "s"} · ${rupees(s.cartTotal)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.weight(1f))
                Text("Review order", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    // ---------------------------------------------------------------------- sheets and dialogs
    if (checkout && b != null) ModalBottomSheet(onDismissRequest = { checkout = false }) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Your order from ${b.name}", style = MaterialTheme.typography.titleLarge)
            s.cart.forEach { (id, q) ->
                val it = s.items.firstOrNull { x -> x.id == id } ?: return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$q × ${it.name}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(rupees(it.price * q), style = MaterialTheme.typography.bodyLarge)
                }
            }
            HorizontalDivider()
            Row {
                Text("Total", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(rupees(s.cartTotal), style = MaterialTheme.typography.titleMedium)
            }
            OutlinedTextField(
                s.note, vm::onNote, label = { Text("Note for the restaurant (optional)") }, placeholder = { Text("Less spicy, ready by 1 pm…") },
                modifier = Modifier.fillMaxWidth(), maxLines = 3, shape = RoundedCornerShape(16.dp),
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ShoppingBag, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("Pickup only. You'll see when it's ready, then collect it and pay cash at the restaurant.", style = MaterialTheme.typography.bodySmall)
            }
            if (b.isOpen() == false) Text("They look closed right now. They'll see your order when they open.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            PrimaryButton("Place order · ${rupees(s.cartTotal)}", vm::placeOrder, loading = s.placing, enabled = canOrder)
        }
    }

    openItem?.let { item ->
        ModalBottomSheet(onDismissRequest = { openItem = null }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item.photoUrl?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(20.dp))) }
                Text(item.name, style = MaterialTheme.typography.titleLarge)
                Text(rupees(item.price) + (item.unit?.let { " / $it" } ?: ""), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                item.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (!item.available) Text("Sold out for now", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                if (owner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { openItem = null; onEditItem(item.id) }, modifier = Modifier.weight(1f)) { Text("Edit") }
                        OutlinedButton(onClick = { openItem = null; vm.toggleAvailable(item) }, modifier = Modifier.weight(1f)) { Text(if (item.available) "Mark sold out" else "Back in stock") }
                    }
                    TextButton(onClick = { openItem = null; vm.deleteItem(item) }) { Text("Delete item", color = MaterialTheme.colorScheme.error) }
                } else {
                    if (canOrder && item.available) PrimaryButton("Add to order", { vm.add(item); openItem = null })
                    var reportItem by remember { mutableStateOf(false) }
                    TextButton(onClick = { reportItem = true }) { Text("Report this item") }
                    if (reportItem) ReportDialog(onDismiss = { reportItem = false }, onReport = { r -> reportItem = false; openItem = null; vm.report("business_item", item.id, r) }, title = "Report this item")
                }
            }
        }
    }

    openOffer?.let { o ->
        ModalBottomSheet(onDismissRequest = { openOffer = null }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                o.photoUrl?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(20.dp))) }
                o.badge?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = Color(0xFFE85D3F)) }
                Text(o.title, style = MaterialTheme.typography.titleLarge)
                o.details?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(endsLabel(o.endsAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (owner) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { openOffer = null; onEditOffer(o.id) }, modifier = Modifier.weight(1f)) { Text("Edit") }
                    OutlinedButton(onClick = { openOffer = null; vm.deleteOffer(o) }, modifier = Modifier.weight(1f)) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                } else {
                    var reportOffer by remember { mutableStateOf(false) }
                    TextButton(onClick = { reportOffer = true }) { Text("Report this offer") }
                    if (reportOffer) ReportDialog(onDismiss = { reportOffer = false }, onReport = { r -> reportOffer = false; openOffer = null; vm.report("offer", o.id, r) }, title = "Report this offer")
                }
            }
        }
    }

    if (reportBiz && b != null) ReportDialog(onDismiss = { reportBiz = false }, onReport = { r -> reportBiz = false; vm.report("business", b.id, r) }, title = "Report this business")
    if (confirmDelete && b != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${b.name}?") },
        text = { Text("Its photos, menu, offers and orders will be removed for everyone. This can't be undone.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteBusiness() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun SectionHead(title: String, action: String?, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick = onAction) { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(action) }
    }
}
