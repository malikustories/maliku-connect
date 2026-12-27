package com.minicoy.connect.ui.classifieds

import com.minicoy.connect.ui.directory.WhatsAppGreen
import com.minicoy.connect.R
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.rounded.Close
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import com.minicoy.connect.ui.components.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import com.minicoy.connect.ui.components.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.minicoy.connect.data.Classified
import com.minicoy.connect.data.ClassifiedGroup
import com.minicoy.connect.data.ClassifiedInput
import com.minicoy.connect.data.ImageCompressor
import com.minicoy.connect.data.SellCategories
import com.minicoy.connect.data.Villages
import com.minicoy.connect.data.kindLabel
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.model.rupees
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.EmptyState
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.IslandChip
import com.minicoy.connect.ui.components.IslandFab
import com.minicoy.connect.ui.components.MinicoyTextField
import com.minicoy.connect.ui.components.PrimaryButton
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.components.timeAgo
import com.minicoy.connect.ui.directory.dial
import com.minicoy.connect.ui.directory.openWhatsApp
import com.minicoy.connect.ui.feed.ReportDialog
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.social.SubScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

private val LostTone = Color(0xFFD0453F)
private val FoundTone = Color(0xFF2E9E5B)

/** The 3D object that stands for a group while it's empty. */
private fun ClassifiedGroup.thing() = when (kinds.first()) {
    "catch" -> com.minicoy.connect.ui.three.Thing.Fish
    "lost", "found" -> com.minicoy.connect.ui.three.Thing.Chest
    "hiring", "service" -> com.minicoy.connect.ui.three.Thing.Letter
    else -> com.minicoy.connect.ui.three.Thing.Shop
}

fun ClassifiedGroup.emptyBody() = when (this) {
    ClassifiedGroup.Sell -> "Sell a boat, bike, phone or anything else to neighbours. Posts stay up for 30 days."
    ClassifiedGroup.Catch -> "Fishermen: post what you caught today with the price per kg. It disappears at midnight."
    ClassifiedGroup.LostFound -> "Lost something, or found something? Post it with a photo and where."
    ClassifiedGroup.Jobs -> "Shops can post openings; anyone can offer a service like painting, tuition or repairs."
}

private fun Classified.priceLine(): String? = price?.let { rupees(it) + (priceUnit?.let { u -> " $u" } ?: "") }

@Composable
private fun KindBadge(kind: String) {
    val c = when (kind) { "lost" -> LostTone; "found" -> FoundTone; else -> MaterialTheme.colorScheme.primary }
    Text(kindLabel(kind), style = MaterialTheme.typography.labelMedium, color = c,
        modifier = Modifier.clip(CircleShape).background(c.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 3.dp))
}

// ====================================================================== list

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClassifiedsScreen(groupKey: String, onBack: () -> Unit, onOpen: (String) -> Unit, onPost: (String) -> Unit) {
    val group = ClassifiedGroup.of(groupKey)
    val repo = appContainer().classifiedsRepository
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Classified>?>(null) }
    var mine by remember { mutableStateOf<List<Classified>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var endReached by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }   // category or kind
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    fun load() = scope.launch {
        try {
            val first = repo.list(group); items = first; endReached = first.size < 30
            mine = repo.mine(group).filter { !it.live }
            error = null
        } catch (e: Exception) { error = e.toUserMessage() }
        refreshing = false
    }
    fun more() {
        val cur = items ?: return
        if (loadingMore || endReached || cur.isEmpty()) return
        loadingMore = true
        scope.launch {
            try { val next = repo.list(group, cur.last().createdAt); items = cur + next.filter { n -> cur.none { it.id == n.id } }; endReached = next.size < 30 } catch (_: Exception) { }
            loadingMore = false
        }
    }
    LaunchedEffect(groupKey) { load() }
    LaunchedEffect(Unit) { repo.changes.collect { load() } }
    LaunchedEffect(listState) {
        snapshotFlow { val i = listState.layoutInfo; (i.visibleItemsInfo.lastOrNull()?.index ?: 0) >= i.totalItemsCount - 4 }
            .distinctUntilChanged().filter { it }.collect { more() }
    }

    val shown by remember(items, filter, query) {
        derivedStateOf {
            (items ?: emptyList()).filter { c ->
                (filter == null || c.category == filter || c.kind == filter) &&
                    (query.isBlank() || listOfNotNull(c.title, c.details, c.place, c.village).any { it.contains(query.trim(), ignoreCase = true) })
            }
        }
    }

    SubScreen(group.title, onBack) {
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refreshing = true; load() }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    OutlinedTextField(
                        query, { query = it.take(60) }, singleLine = true, placeholder = { Text("Search ${group.title.lowercase()}") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) }, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(),
                    )
                }
                val chips: List<Pair<String, String>> = when (group) {
                    ClassifiedGroup.Sell -> SellCategories.all
                    ClassifiedGroup.LostFound -> listOf("lost" to "Lost", "found" to "Found")
                    ClassifiedGroup.Jobs -> listOf("hiring" to "Hiring", "offering" to "Services offered")
                    else -> emptyList()
                }
                if (chips.isNotEmpty()) item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        IslandChip("All", filter == null, { filter = null })
                        chips.forEach { (k, l) -> IslandChip(l, filter == k, { filter = k }) }
                    }
                }
                when {
                    items == null && error == null -> item { SkeletonCards(3) }
                    items == null -> item { ErrorBanner(error) }
                    shown.isEmpty() -> item {
                        EmptyState(if (query.isNotBlank() || filter != null) "Nothing matches" else "Nothing here yet", group.emptyBody(),
                            icon = LineIcons.Store, ctaLabel = "Post", onCta = { onPost(group.kinds.first()) }, thing = group.thing())
                    }
                    else -> items(shown, key = { it.id }) { c -> ClassifiedCard(c) { onOpen(c.id) } }
                }
                if (loadingMore) item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) } }
                if (mine.isNotEmpty()) {
                    item { Text("Your closed or ended posts", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
                    items(mine, key = { "m-" + it.id }) { c -> ClassifiedCard(c, dim = true) { onOpen(c.id) } }
                }
            }
        }
        IslandFab(if (group == ClassifiedGroup.Catch) "Post catch" else "Post", Icons.Rounded.Add, { onPost(group.kinds.first()) })
    }
}

@Composable
fun ClassifiedCard(c: Classified, dim: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressScale(0.98f).islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick).padding(12.dp).graphicsLayer { alpha = if (dim) 0.6f else 1f },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
            val photo = c.photos.firstOrNull()
            if (photo != null) AsyncImage(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(if (c.kind == "lost" || c.kind == "found") Icons.Rounded.Place else Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (c.kind != "sell" && c.kind != "catch") KindBadge(c.kind)
                if (c.kind == "sell") Text(SellCategories.label(c.category), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!c.open) Text(c.status.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                else if (c.expired) Text("Ended", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            }
            Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            c.priceLine()?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
            Text(
                listOfNotNull(c.quantity, c.place ?: c.village, timeAgo(c.createdAt)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ====================================================================== detail

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClassifiedScreen(id: String, me: Profile, onBack: () -> Unit, onEdit: (String, String) -> Unit, onOpenUser: (String) -> Unit) {
    val repo = appContainer().classifiedsRepository
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var c by remember { mutableStateOf<Classified?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reporting by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    fun load() = scope.launch { c = runCatching { repo.get(id) }.getOrNull(); loading = false }
    fun act(done: String, back: Boolean = false, block: suspend () -> Unit) = scope.launch {
        try { block(); if (back) onBack() else { snackbar.showSnackbar(done); load() } } catch (e: Exception) { snackbar.showSnackbar(e.toUserMessage()) }
    }
    LaunchedEffect(id) { load() }

    SubScreen(c?.let { kindLabel(it.kind) } ?: "", onBack) {
        val x = c
        when {
            x == null && loading -> SkeletonCards(2, Modifier.padding(top = 8.dp))
            x == null -> EmptyState("This post is gone", "It may have been removed or ended a while ago.", thing = com.minicoy.connect.ui.three.Thing.Shell, icon = LineIcons.Store)
            else -> {
                val mineNow = x.ownerId == me.id
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
                    if (x.photos.isNotEmpty()) {
                        val pager = rememberPagerState { x.photos.size }
                        Box(Modifier.fillMaxWidth().height(280.dp)) {
                            HorizontalPager(pager, Modifier.fillMaxSize()) { i -> AsyncImage(x.photos[i], null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                            if (x.photos.size > 1) Text("${pager.currentPage + 1}/${x.photos.size}", color = Color.White, style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            KindBadge(x.kind)
                            if (x.kind == "sell") Text(SellCategories.label(x.category), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!x.open) Text(x.status.replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                            else if (x.expired) Text("Ended", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                        }
                        Text(x.title, style = MaterialTheme.typography.headlineMedium)
                        x.priceLine()?.let { Text(it, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) }
                        x.quantity?.let { Text("Quantity: $it", style = MaterialTheme.typography.bodyLarge) }
                        listOfNotNull(x.place, x.village).joinToString(", ").takeIf { it.isNotEmpty() }?.let {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Place, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        x.details?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                        Text(
                            "Posted ${timeAgo(x.createdAt)} by ${x.owner?.fullName ?: "a member"}" + (x.owner?.username?.let { " (@$it)" } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onOpenUser(x.ownerId) },
                        )
                        if (x.kind == "catch") Text("Today's catch posts disappear at midnight.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        if (!mineNow && x.live) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            x.phone?.let { p -> FilledTonalButton(onClick = { dial(context, p) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) { Icon(Icons.Rounded.Call, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Call") } }
                            (x.whatsapp ?: x.phone)?.let { w -> FilledTonalButton(onClick = { openWhatsApp(context, w) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) { Icon(painterResource(R.drawable.ic_whatsapp), "WhatsApp", Modifier.size(26.dp), tint = WhatsAppGreen) } }
                        }
                        if (mineNow) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onEdit(x.kind, x.id) }, enabled = x.open, modifier = Modifier.weight(1f)) { Text("Edit") }
                                when {
                                    !x.open -> OutlinedButton(onClick = { act("Reopened") { repo.setStatus(x.id, "open") } }, enabled = !x.expired, modifier = Modifier.weight(1f)) { Text("Reopen") }
                                    x.kind == "sell" || x.kind == "catch" -> OutlinedButton(onClick = { act("Marked as sold") { repo.setStatus(x.id, "sold") } }, modifier = Modifier.weight(1f)) { Text("Mark sold") }
                                    x.kind == "lost" || x.kind == "found" -> OutlinedButton(onClick = { act("Marked as resolved") { repo.setStatus(x.id, "resolved") } }, modifier = Modifier.weight(1f)) { Text("Resolved") }
                                    else -> OutlinedButton(onClick = { act("Closed") { repo.setStatus(x.id, "closed") } }, modifier = Modifier.weight(1f)) { Text("Close") }
                                }
                            }
                            TextButton(onClick = { confirmDelete = true }) { Text("Delete post", color = MaterialTheme.colorScheme.error) }
                        } else {
                            if (me.isStaff) TextButton(onClick = { confirmDelete = true }) { Text("Remove (moderator)", color = MaterialTheme.colorScheme.error) }
                            TextButton(onClick = { reporting = true }) { Text("Report this post") }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (reporting) ReportDialog(onDismiss = { reporting = false }, onReport = { r -> reporting = false; act("Thanks. A moderator will look at it.") { repo.report(id, r) } }, title = "Report this post")
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this post?") },
        text = { Text("It and its photos will be removed for everyone.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; act("Deleted", back = true) { repo.delete(id) } }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

// ====================================================================== post / edit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditClassifiedScreen(kindArg: String, id: String?, me: Profile, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val repo = appContainer().classifiedsRepository
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val group = ClassifiedGroup.ofKind(kindArg)
    var kind by rememberSaveable { mutableStateOf(kindArg) }
    var title by rememberSaveable { mutableStateOf("") }
    var details by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(if (kindArg == "sell") null else null) }
    var price by rememberSaveable { mutableStateOf("") }
    var priceUnit by rememberSaveable { mutableStateOf(if (kindArg == "catch") "per kg" else "") }
    var quantity by rememberSaveable { mutableStateOf("") }
    var village by rememberSaveable { mutableStateOf(me.village) }
    var place by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var whatsapp by rememberSaveable { mutableStateOf("") }
    val photos = remember { mutableStateListOf<String>() }
    val uploadedNow = remember { mutableStateListOf<String>() }
    var uploading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(id == null) }

    LaunchedEffect(id) {
        // Couldn't be read: say so and leave Save off, rather than save an empty listing over the real one.
        val saved = try { id?.let { repo.get(it) } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = e.toUserMessage(); return@LaunchedEffect }
        saved?.let { c ->
            kind = c.kind; title = c.title; details = c.details.orEmpty(); category = c.category
            price = c.price?.let { p -> if (p % 1.0 == 0.0) p.toLong().toString() else p.toString() } ?: ""
            priceUnit = c.priceUnit.orEmpty(); quantity = c.quantity.orEmpty(); village = c.village; place = c.place.orEmpty()
            phone = c.phone.orEmpty(); whatsapp = c.whatsapp.orEmpty(); photos.clear(); photos.addAll(c.photos)
        }
        loaded = true
    }
    // Leaving without saving deletes photos uploaded during this visit.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (!saving) uploadedNow.toList().forEach { u -> kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { repo.discardPhoto(u) } } } }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null && photos.size < 4) {
            uploading = true
            scope.launch {
                try { val url = repo.uploadPhoto(ImageCompressor.compress(context.applicationContext, uri, maxSide = 1280)); photos += url; uploadedNow += url }
                catch (e: Exception) { error = e.toUserMessage() }
                uploading = false
            }
        }
    }

    val needsPrice = kind == "catch"
    val canSave = loaded && title.trim().length >= 2 && (kind != "sell" || category != null) && (!needsPrice || price.toDoubleOrNull() != null) &&
        (phone.isNotBlank() || whatsapp.isNotBlank()) && !uploading && !saving

    SubScreen(if (id == null) "Post: ${group.title}" else "Edit post", onBack) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (group.kinds.size > 1 && id == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.kinds.forEach { k -> IslandChip(kindLabel(k), kind == k, { kind = k }) }
                }
                if (kind == "sell") {
                    Text("Category", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SellCategories.all.forEach { (k, l) -> IslandChip(l, category == k, { category = k }) }
                    }
                }
                MinicoyTextField(title, { title = it.take(100) }, when (kind) {
                    "catch" -> "Fish (e.g. Yellowfin tuna)"; "lost" -> "What did you lose?"; "found" -> "What did you find?"
                    "hiring" -> "Job (e.g. Shop helper wanted)"; "offering" -> "Service (e.g. AC repair)"; else -> "What are you selling?"
                }, maxLength = 100)
                if (kind == "sell" || kind == "catch" || kind == "hiring" || kind == "offering") Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MinicoyTextField(price, { price = it.filter { ch -> ch.isDigit() || ch == '.' }.take(10) }, if (kind == "catch") "Price per kg (₹)" else if (kind == "sell") "Price (₹)" else "Pay (₹, optional)",
                        keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                    if (kind != "catch") MinicoyTextField(priceUnit, { priceUnit = it.take(20) }, if (kind == "sell") "e.g. negotiable" else "e.g. per day", modifier = Modifier.weight(1f), maxLength = 20)
                }
                if (kind == "catch") MinicoyTextField(quantity, { quantity = it.take(40) }, "How much (e.g. 40 kg)", maxLength = 40)
                if (kind == "lost" || kind == "found" || kind == "catch") MinicoyTextField(place, { place = it.take(100) }, if (kind == "catch") "Where to buy (e.g. north jetty)" else "Where (e.g. near the hospital)", maxLength = 100)
                MinicoyTextField(details, { details = it.take(1000) }, "Details (optional)", singleLine = false, minLines = 3, maxLength = 1000)
                Text("Village", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Villages.all.forEach { v -> IslandChip(v, village == v, { village = v }) }
                }
                MinicoyTextField(phone, { phone = it.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' }.take(16) }, "Phone", keyboardType = KeyboardType.Phone)
                MinicoyTextField(whatsapp, { whatsapp = it.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' }.take(16) }, "WhatsApp (if different)", keyboardType = KeyboardType.Phone)
                Text("Photos (up to 4)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    photos.forEach { url ->
                        Box(Modifier.size(88.dp).clip(RoundedCornerShape(14.dp))) {
                            AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            Icon(Icons.Rounded.Close, "Remove photo", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                                .clickable { photos.remove(url); if (url in uploadedNow) { uploadedNow.remove(url); scope.launch { repo.discardPhoto(url) } } }.padding(4.dp))
                        }
                    }
                    if (photos.size < 4) Box(
                        Modifier.size(88.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                            .clickable(enabled = !uploading) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        contentAlignment = Alignment.Center,
                    ) { if (uploading) CircularProgressIndicator(Modifier.size(24.dp)) else Icon(Icons.Rounded.AddAPhoto, "Add photo", tint = MaterialTheme.colorScheme.primary) }
                }
                Text(
                    when (kind) { "catch" -> "Disappears at midnight tonight."; "lost", "found" -> "Stays up for 60 days or until you mark it resolved."; else -> "Stays up for 30 days or until you close it." },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ErrorBanner(error)
            }
            Box(Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
                PrimaryButton(if (id == null) "Post" else "Save", {
                    saving = true; error = null
                    scope.launch {
                        try {
                            val saved = repo.save(id, ClassifiedInput(
                                kind = kind, title = title.trim(), details = details.trim().ifEmpty { null },
                                category = if (kind == "sell") category else null,
                                price = price.toDoubleOrNull(), priceUnit = if (kind == "catch") "per kg" else priceUnit.trim().ifEmpty { null },
                                quantity = quantity.trim().ifEmpty { null }, village = village, place = place.trim().ifEmpty { null },
                                phone = phone.trim().ifEmpty { null }, whatsapp = whatsapp.trim().ifEmpty { null }, photos = photos.toList(),
                            ))
                            uploadedNow.clear()
                            onSaved(saved.id)
                        } catch (e: Exception) { error = e.toUserMessage(); saving = false }
                    }
                }, enabled = canSave, loading = saving)
            }
        }
    }
}

