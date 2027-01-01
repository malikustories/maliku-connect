package com.minicoy.connect.ui.island

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import com.minicoy.connect.ui.components.AlertDialog
import com.minicoy.connect.ui.components.DropdownMenu
import com.minicoy.connect.ui.components.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import com.minicoy.connect.ui.components.FilledTonalIconButton
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.minicoy.connect.ui.components.Switch
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minicoy.connect.data.BloodDonor
import com.minicoy.connect.data.BloodGroups
import com.minicoy.connect.data.DonorInput
import com.minicoy.connect.data.Poll
import com.minicoy.connect.data.Villages
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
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
import com.minicoy.connect.ui.market.endsLabel
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.social.SubScreen
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset

// ====================================================================== polls

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PollsScreen(me: Profile, onBack: () -> Unit, onOpenUser: (String) -> Unit) {
    val repo = appContainer().islandRepository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var polls by remember { mutableStateOf<List<Poll>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    val voting = remember { mutableStateListOf<String>() }
    fun load() = scope.launch {
        try { polls = repo.polls(); error = null } catch (e: Exception) { error = e.toUserMessage() }
        refreshing = false
    }
    fun act(done: String?, block: suspend () -> Unit) = scope.launch {
        try { block(); done?.let { snackbar.showSnackbar(it) } } catch (e: Exception) { snackbar.showSnackbar(e.toUserMessage()) }
        load()
    }
    LaunchedEffect(Unit) { load() }

    SubScreen("Polls", onBack) {
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refreshing = true; load() }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val list = polls
                when {
                    list == null && error == null -> item { SkeletonCards(2) }
                    list == null -> item { ErrorBanner(error) }
                    list.isEmpty() -> item { EmptyState("No polls yet", "Ask the island something: best time for a meeting, which game to play on Eid…", thing = com.minicoy.connect.ui.three.Thing.Ballot, ctaLabel = "Create a poll", onCta = { creating = true }) }
                    else -> items(list, key = { it.id }) { p ->
                        PollCard(
                            p, mine = p.authorId == me.id, staff = me.isStaff, busy = p.id in voting,
                            onVote = { i -> voting += p.id; act(null) { repo.vote(p.id, i) }.invokeOnCompletion { voting -= p.id } },
                            onDelete = { act("Poll deleted") { repo.deletePoll(p.id) } },
                            onReport = { r -> act("Thanks. A moderator will look at it.") { repo.report("poll", p.id, r) } },
                            onAuthor = { onOpenUser(p.authorId) },
                        )
                    }
                }
            }
        }
        IslandFab("New poll", Icons.Rounded.Check, { creating = true }, expanded = true, visible = true)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }
    if (creating) CreatePollSheet(onDismiss = { creating = false }, onCreate = { q, opts, village, ends ->
        creating = false
        act("Poll posted") { repo.createPoll(q, opts, village, ends) }
    })
}

@Composable
private fun PollCard(p: Poll, mine: Boolean, staff: Boolean, busy: Boolean, onVote: (Int) -> Unit, onDelete: () -> Unit, onReport: (String) -> Unit, onAuthor: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    val showResults = p.myVote != null || p.ended || mine
    Column(Modifier.fillMaxWidth().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.authorAvatar, p.authorName, 32.dp, Modifier.clickable(onClick = onAuthor))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(p.authorName, style = MaterialTheme.typography.titleSmall)
                Text(listOfNotNull(p.authorUsername?.let { "@$it" }, p.village, timeAgo(p.createdAt)).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                DropdownMenu(menu, { menu = false }) {
                    if (mine || staff) DropdownMenuItem(text = { Text("Delete poll", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                    if (!mine) DropdownMenuItem(text = { Text("Report") }, onClick = { menu = false; reporting = true })
                }
            }
        }
        Text(p.question, style = MaterialTheme.typography.titleMedium)
        p.options.forEachIndexed { i, opt ->
            val count = p.counts.getOrElse(i) { 0 }
            val share = if (p.total > 0) count.toFloat() / p.total else 0f
            val fill by animateFloatAsState(if (showResults) share else 0f, tween(700), label = "bar")
            val chosen = p.myVote == i
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(enabled = !showResults && !p.ended && !busy) { onVote(i) },
            ) {
                // The bar takes its height from the row, which only has a minimum one.
                Box(Modifier.matchParentSize()) { Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(MaterialTheme.colorScheme.primary.copy(alpha = if (chosen) 0.35f else 0.18f))) }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (chosen) { Icon(Icons.Rounded.Check, "Your vote", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
                    Text(opt, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (showResults) Text("${(share * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        Text(
            "${p.total} vote${if (p.total == 1) "" else "s"} · " + if (p.ended) "Final results" else endsLabel(p.endsAt) + if (!showResults) " · tap to vote" else "",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (reporting) ReportDialog(onDismiss = { reporting = false }, onReport = { r -> reporting = false; onReport(r) }, title = "Report this poll")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CreatePollSheet(onDismiss: () -> Unit, onCreate: (String, List<String>, String?, String) -> Unit) {
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var days by remember { mutableStateOf(3) }
    var village by remember { mutableStateOf<String?>(null) }
    val filled = options.map { it.trim() }.filter { it.isNotEmpty() }
    val ok = question.trim().length >= 5 && filled.size >= 2 && filled.distinctBy { it.lowercase() }.size == filled.size
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("New poll", style = MaterialTheme.typography.titleLarge)
            MinicoyTextField(question, { question = it.take(200) }, "Question", singleLine = false, minLines = 2, maxLength = 200)
            options.forEachIndexed { i, o ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MinicoyTextField(o, { options[i] = it.take(80) }, "Option ${i + 1}", modifier = Modifier.weight(1f), maxLength = 80)
                    if (options.size > 2) IconButton(onClick = { options.removeAt(i) }) { Icon(Icons.Rounded.Close, "Remove option") }
                }
            }
            if (options.size < 4) TextButton(onClick = { options += "" }) { Text("+ Add option") }
            Text("Runs for", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "1 day", 3 to "3 days", 7 to "1 week", 14 to "2 weeks").forEach { (d, l) -> IslandChip(l, days == d, { days = d }) }
            }
            Text("For a village (optional)", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IslandChip("Whole island", village == null, { village = null })
                Villages.all.dropLast(1).forEach { v -> IslandChip(v, village == v, { village = v }) }
            }
            Text("Votes are secret. Everyone sees the totals after they vote.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PrimaryButton("Post poll", {
                onCreate(question, filled, village, java.time.OffsetDateTime.now(ZoneOffset.UTC).plusDays(days.toLong()).toString())
            }, enabled = ok)
        }
    }
}

// ====================================================================== blood donors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DonorsScreen(me: Profile, onBack: () -> Unit, onOpenUser: (String) -> Unit) {
    val repo = appContainer().islandRepository
    val cache = appContainer().offlineCache
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    // The last list seen shows at once: in an emergency there may be no internet, but calls still work.
    var donors by remember { mutableStateOf(cache.read<List<BloodDonor>>("donors")) }
    var mine by remember { mutableStateOf(donors?.firstOrNull { it.userId == me.id }) }
    var error by remember { mutableStateOf<String?>(null) }
    var group by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    fun load() = scope.launch {
        try {
            val fresh = repo.donors()
            donors = fresh; mine = repo.myDonorCard(); error = null
            cache.write("donors", fresh)
        } catch (e: Exception) { error = e.toUserMessage() }
        refreshing = false
    }
    LaunchedEffect(Unit) { load() }

    SubScreen("Blood donors", onBack) {
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refreshing = true; load() }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Column(
                        Modifier.fillMaxWidth().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).background(Color(0xFFD0453F).copy(alpha = 0.10f)).clickable { editing = true }.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val m = mine
                        Text(if (m == null) "Become a donor" else "Your donor card: ${m.bloodGroup}" + if (!m.visible) " (hidden)" else "", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (m == null) "Add your blood group and number so neighbours can call you in an emergency. You can hide yourself any time."
                            else if (m.visible) "People can see your group, village and number. Tap to edit or hide."
                            else "You're hidden from the list. Tap to show yourself again.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        IslandChip("All", group == null, { group = null })
                        BloodGroups.all.forEach { g ->
                            val n = donors?.count { it.bloodGroup == g } ?: 0
                            IslandChip(if (n > 0) "$g · $n" else g, group == g, { group = g })
                        }
                    }
                }
                val all = donors
                if (all != null && error != null) item { com.minicoy.connect.ui.components.OfflineBanner(inset = 0.dp) }
                when {
                    all == null && error == null -> item { SkeletonCards(3) }
                    all == null -> item { ErrorBanner(error) }
                    else -> {
                        val shown = all.filter { group == null || it.bloodGroup == group }.sortedBy { it.village != me.village }
                        if (shown.isEmpty()) item { EmptyState(if (group == null) "No donors yet" else "No $group donors yet", "Be the first: tap \"Become a donor\" above.", thing = com.minicoy.connect.ui.three.Thing.Drop, icon = LineIcons.Drop) }
                        items(shown, key = { it.userId }) { d -> DonorRow(d, onCall = { dial(context, d.phone) }, onWhatsApp = { openWhatsApp(context, d.phone) }, onOpen = { onOpenUser(d.userId) }) }
                    }
                }
                item {
                    Text("In an emergency also call the Minicoy hospital. Only call donors for real needs: misuse can be reported.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
    }

    if (editing) DonorSheet(
        current = mine, myVillage = me.village,
        onDismiss = { editing = false },
        onSave = { input -> editing = false; scope.launch { try { repo.saveDonor(input.copy(userId = repo.myId)); snackbar.showSnackbar("Saved. Thank you!") } catch (e: Exception) { snackbar.showSnackbar(e.toUserMessage()) }; load() } },
        onLeave = { editing = false; scope.launch { try { repo.leaveDonors(); snackbar.showSnackbar("You're off the donor list") } catch (e: Exception) { snackbar.showSnackbar(e.toUserMessage()) }; load() } },
    )
}

@Composable
private fun DonorRow(d: BloodDonor, onCall: () -> Unit, onWhatsApp: () -> Unit, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFD0453F).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Text(d.bloodGroup, style = MaterialTheme.typography.titleMedium, color = Color(0xFFD0453F))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clickable(onClick = onOpen)) {
            Text(d.profile?.fullName ?: "Donor", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(d.village, d.lastDonated?.let { "last gave ${it}" }).joinToString(" · ").ifEmpty { "Minicoy" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            d.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2) }
        }
        Spacer(Modifier.width(8.dp))
        FilledTonalIconButton(onClick = onWhatsApp) { Icon(androidx.compose.ui.res.painterResource(com.minicoy.connect.R.drawable.ic_whatsapp), "WhatsApp ${d.profile?.fullName ?: ""}", Modifier.size(24.dp)) }
        // Room between the two, so nobody calls when they meant to write.
        Spacer(Modifier.width(12.dp))
        FilledTonalIconButton(onClick = onCall) { Icon(Icons.Rounded.Call, "Call ${d.profile?.fullName ?: ""}") }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DonorSheet(current: BloodDonor?, myVillage: String?, onDismiss: () -> Unit, onSave: (DonorInput) -> Unit, onLeave: () -> Unit) {
    var group by remember { mutableStateOf(current?.bloodGroup) }
    var village by remember { mutableStateOf(current?.village ?: myVillage) }
    var phone by remember { mutableStateOf(current?.phone ?: "") }
    var visible by remember { mutableStateOf(current?.visible ?: true) }
    var note by remember { mutableStateOf(current?.note ?: "") }
    var donatedRecently by remember { mutableStateOf(current?.lastDonated != null) }
    var confirmLeave by remember { mutableStateOf(false) }
    val phoneOk = Regex("^\\+?[0-9 ]{6,16}$").matches(phone.trim())
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (current == null) "Become a donor" else "Your donor card", style = MaterialTheme.typography.titleLarge)
            Text("Blood group", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BloodGroups.all.forEach { g -> IslandChip(g, group == g, { group = g }) }
            }
            Text("Village", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Villages.all.forEach { v -> IslandChip(v, village == v, { village = v }) }
            }
            MinicoyTextField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(16) }, "Phone number (shown to members)", keyboardType = KeyboardType.Phone)
            MinicoyTextField(note, { note = it.take(200) }, "Note (optional, e.g. call after 5 pm)", maxLength = 200)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Gave blood in the last 3 months", modifier = Modifier.weight(1f))
                Switch(donatedRecently, { donatedRecently = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Show me on the list")
                    Text("Turn off to hide yourself without leaving", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(visible, { visible = it })
            }
            PrimaryButton("Save", {
                onSave(DonorInput("", group!!, village, phone.trim(), visible, if (donatedRecently) (current?.lastDonated ?: LocalDate.now().toString()) else null, note.trim().ifEmpty { null }))
            }, enabled = group != null && phoneOk)
            if (current != null) TextButton(onClick = { confirmLeave = true }) { Text("Remove me from the donor list", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Leave the donor list?") },
        text = { Text("Your blood group and number will be deleted. You can join again any time.") },
        confirmButton = { TextButton(onClick = { confirmLeave = false; onLeave() }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
    )
}
