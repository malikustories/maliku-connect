package com.minicoy.connect.ui.safety

import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.components.TopBarButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import com.minicoy.connect.ui.components.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import com.minicoy.connect.ui.components.DropdownMenu
import com.minicoy.connect.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.minicoy.connect.ui.components.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.ModerationRepository
import com.minicoy.connect.data.ReportItem
import com.minicoy.connect.data.TeamMember
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.timeAgo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class ModerationViewModel(private val repo: ModerationRepository) : ViewModel() {
    data class State(
        val reports: List<ReportItem> = emptyList(),
        val includeClosed: Boolean = false,
        val loading: Boolean = true,
        val refreshing: Boolean = false,
        val busy: Set<String> = emptySet(),
        val teamQuery: String = "",
        val team: List<TeamMember> = emptyList(),
        val teamLoading: Boolean = true,
        val error: String? = null,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load(spinner = false)
        viewModelScope.launch {
            _state.map { it.teamQuery.trim() }.distinctUntilChanged().debounce(300).collectLatest { q ->
                _state.update { it.copy(teamLoading = true) }
                try { _state.update { it.copy(team = repo.team(q)) } }
                catch (e: Exception) { if (e is CancellationException) throw e; _state.update { it.copy(message = e.toUserMessage()) } }
                finally { _state.update { it.copy(teamLoading = false) } }
            }
        }
    }

    fun refresh() = load(spinner = true)

    fun setIncludeClosed(v: Boolean) {
        _state.update { it.copy(includeClosed = v) }
        load(spinner = false)
    }

    private fun load(spinner: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = spinner, error = null) }
            try { _state.update { it.copy(reports = repo.reports(it.includeClosed)) } }
            catch (e: Exception) { _state.update { it.copy(error = e.toUserMessage()) } }
            finally { _state.update { it.copy(loading = false, refreshing = false) } }
        }
    }

    fun resolve(r: ReportItem, action: String) = act(r.id, when (action) {
        "remove" -> "Removed. Related reports are closed."
        "dismiss" -> "Report dismissed"
        else -> "Marked as reviewed"
    }) { repo.resolve(r.id, action) }

    fun setSuspended(userId: String, name: String, value: Boolean) =
        act(userId, if (value) "$name is suspended: they can read but not post or message." else "$name can post again.") {
            repo.setSuspended(userId, value)
        }

    fun setRole(m: TeamMember, role: String) = act(m.id, "${m.fullName} is now ${roleLabel(role).lowercase()}.") {
        repo.setRole(m.id, role)
        _state.update { s -> s.copy(team = s.team.map { if (it.id == m.id) it.copy(role = role, suspended = false) else it }) }
    }

    fun onTeamQuery(q: String) = _state.update { it.copy(teamQuery = q.take(40)) }
    fun messageShown() = _state.update { it.copy(message = null) }

    private fun act(key: String, success: String, block: suspend () -> Unit) {
        if (key in _state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = it.busy + key) }
            try {
                block()
                _state.update { it.copy(message = success) }
                load(spinner = false)
            } catch (e: Exception) {
                _state.update { it.copy(message = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(busy = it.busy - key) }
            }
        }
    }
}

fun roleLabel(role: String) = when (role) { "admin" -> "Admin"; "moderator" -> "Moderator"; else -> "Member" }

private fun typeLabel(t: String) = when (t) {
    "post" -> "Post"; "comment" -> "Comment"; "announcement" -> "News"; "directory" -> "Listing"
    "message" -> "Chat message"; "profile" -> "Person"
    "business" -> "Business"; "business_item" -> "Menu or product item"; "offer" -> "Offer"; "poll" -> "Poll"; "classified" -> "Listing (sell, catch, lost & found, jobs)"; else -> t
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModerationScreen(
    myId: String,
    isAdmin: Boolean,
    onOpenTarget: (type: String, id: String) -> Unit,
    onBack: () -> Unit,
) {
    val container = appContainer()
    val vm: ModerationViewModel = viewModel { ModerationViewModel(container.moderationRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    Box(Modifier.fillMaxSize().islandPage()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Text("Moderation", style = MaterialTheme.typography.titleLarge)
            }
            if (isAdmin) TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                val open = s.reports.count { it.status == "open" }
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(if (open > 0) "Reports ($open)" else "Reports") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Team") })
            }
            if (tab == 0 || !isAdmin) ReportsTab(s, vm, myId, onOpenTarget) else TeamTab(s, vm, myId)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportsTab(
    s: ModerationViewModel.State,
    vm: ModerationViewModel,
    myId: String,
    onOpenTarget: (String, String) -> Unit,
) {
    PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "filter") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Show closed reports too", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = s.includeClosed, onCheckedChange = vm::setIncludeClosed)
                }
            }
            when {
                s.loading -> item(key = "loading") {
                    SkeletonCards(3, Modifier.padding(top = 8.dp), withAvatar = false)
                }
                s.error != null && s.reports.isEmpty() -> item(key = "error") { ErrorBanner(s.error) }
                s.reports.isEmpty() -> item(key = "empty") {
                    com.minicoy.connect.ui.components.EmptyState(
                        "All clear", "No open reports. The island is calm.",
                        icon = com.minicoy.connect.ui.motion.LineIcons.Sun, motion = com.minicoy.connect.ui.motion.IconMotion.Breathe,
                    )
                }
                else -> items(s.reports, key = { it.id }) { r ->
                    ReportCard(r, busy = r.id in s.busy || (r.authorId != null && r.authorId in s.busy), myId = myId,
                        onResolve = { vm.resolve(r, it) },
                        onSuspend = { v -> r.authorId?.let { vm.setSuspended(it, r.authorName ?: "This person", v) } },
                        onOpen = { onOpenTarget(r.targetType, r.targetId) })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportCard(
    r: ReportItem,
    busy: Boolean,
    myId: String,
    onResolve: (String) -> Unit,
    onSuspend: (Boolean) -> Unit,
    onOpen: () -> Unit,
) {
    var confirm by remember { mutableStateOf<String?>(null) }
    val open = r.status == "open"
    val canOpen = r.targetExists && r.targetType in setOf("post", "announcement", "directory", "business", "classified")
    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                typeLabel(r.targetType),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
            if (r.reportCount > 1) {
                Spacer(Modifier.width(8.dp))
                Text("${r.reportCount} reports", style = MaterialTheme.typography.labelMedium, color = Color(0xFFB5452F))
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (open) timeAgo(r.createdAt) else r.status.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(r.reason, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .clickable(enabled = canOpen, onClick = onOpen)
                .padding(12.dp),
        ) {
            Text(
                when {
                    !r.targetExists -> "Already deleted"
                    r.preview.isNullOrBlank() -> if (r.targetType == "profile") "(no bio)" else "(no text)"
                    else -> r.preview
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (r.targetExists) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            buildString {
                append("By ${r.authorName?.ifBlank { null } ?: "unknown"}")
                if (r.authorSuspended) append(" (suspended)")
                append(" · reported by ${r.reporterName?.ifBlank { null } ?: "an islander"}")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (open || r.authorId != null) {
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (open && r.targetExists && r.targetType != "profile") ActionChip("Remove", danger = true, enabled = !busy) { confirm = "remove" }
                if (open) ActionChip("Dismiss", enabled = !busy) { onResolve("dismiss") }
                if (open && r.targetType == "profile") ActionChip("Mark reviewed", enabled = !busy) { onResolve("reviewed") }
                if (r.authorId != null && r.authorId != myId) {
                    if (r.authorSuspended) ActionChip("Unsuspend", enabled = !busy) { onSuspend(false) }
                    else ActionChip("Suspend author", danger = true, enabled = !busy) { confirm = "suspend" }
                }
                if (canOpen) ActionChip("Open", enabled = true, onClick = onOpen)
            }
        }
    }
    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (what == "remove") "Remove this ${typeLabel(r.targetType).lowercase()}?" else "Suspend ${r.authorName ?: "this person"}?") },
            text = {
                Text(
                    if (what == "remove") "It will be deleted for everyone and all reports about it will be closed. This can't be undone."
                    else "They can still read, but can't post, comment, share news, list services or send messages until unsuspended."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    if (what == "remove") onResolve("remove") else onSuspend(true)
                }) { Text(if (what == "remove") "Remove" else "Suspend") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ActionChip(label: String, danger: Boolean = false, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 40.dp)) {
        Text(label, color = if (danger && enabled) Color(0xFFB5452F) else androidx.compose.ui.graphics.Color.Unspecified)
    }
}

@Composable
private fun TeamTab(s: ModerationViewModel.State, vm: ModerationViewModel, myId: String) {
    Column(Modifier.fillMaxSize()) {
        Text(
            "Moderators handle reports and can pin news, verify listings and suspend accounts. Admins can also change roles.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(24.dp, 16.dp, 24.dp, 12.dp),
        )
        OutlinedTextField(
            value = s.teamQuery,
            onValueChange = vm::onTeamQuery,
            placeholder = { Text("Find someone to promote") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        )
        Text(
            if (s.teamQuery.isBlank()) "Current team" else "People",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp),
        )
        if (s.teamLoading && s.team.isEmpty()) {
            SkeletonCards(3, Modifier.padding(top = 8.dp))
        }
        LazyColumn(Modifier.weight(1f)) {
            items(s.team, key = { it.id }) { m ->
                var menu by remember { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(m.avatarUrl, m.fullName, 48.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (m.id == myId) "${m.fullName} (you)" else m.fullName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            listOfNotNull(m.village, if (m.suspended) "Suspended" else null).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box {
                        OutlinedButton(onClick = { menu = true }, enabled = m.id != myId && m.id !in s.busy) { Text(roleLabel(m.role)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            listOf("member", "moderator", "admin").forEach { r ->
                                DropdownMenuItem(
                                    text = { Text(roleLabel(r)) },
                                    enabled = r != m.role,
                                    onClick = { menu = false; vm.setRole(m, r) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
