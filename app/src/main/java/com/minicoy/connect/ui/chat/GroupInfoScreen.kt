package com.minicoy.connect.ui.chat

import com.minicoy.connect.ui.sea.islandPage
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.RemoveModerator
import com.minicoy.connect.ui.components.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.minicoy.connect.ui.components.Switch
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.ChatRepository
import com.minicoy.connect.data.ConversationEvent
import com.minicoy.connect.data.model.ConversationInfo
import com.minicoy.connect.data.model.MemberRow
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.TopBarButton
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.motion.SkeletonCards
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GroupInfoViewModel(private val id: String, private val repo: ChatRepository) : ViewModel() {
    data class State(
        val info: ConversationInfo? = null,
        val members: List<MemberRow> = emptyList(),
        val loading: Boolean = true,
        val message: String? = null,
        val gone: Boolean = false,
    )

    val myId = repo.myId
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val isAdmin get() = _state.value.members.any { it.userId == myId && it.role == "admin" }
    val canEditInfo get() = _state.value.info?.onlyAdminsEdit != true || isAdmin

    init {
        load()
        viewModelScope.launch {
            repo.conversationEvents(id).collect { e ->
                if (e is ConversationEvent.MembersChanged || e is ConversationEvent.InfoChanged) load()
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            try {
                // In a scope of its own, so losing the signal ends in the message below and not in a crash.
                val (info, members) = coroutineScope {
                    val i = async { repo.conversation(id) }
                    val m = async { repo.memberRows(id) }
                    i.await() to m.await()
                }
                if (info == null || members.none { it.userId == myId }) { _state.update { it.copy(gone = true) }; return@launch }
                _state.update {
                    it.copy(info = info, members = members.sortedWith(compareBy<MemberRow>({ r -> r.userId != myId }, { r -> r.role != "admin" }, { r -> r.profile?.fullName?.lowercase() })))
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(message = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun rename(title: String) = act("Group name updated") { repo.updateGroup(id, title = title.trim()) }
    fun describe(text: String) = act("Description updated") { repo.updateGroup(id, description = text.trim()) }
    fun onlyAdminsSend(on: Boolean) = act(null) { repo.updateGroup(id, onlyAdminsSend = on) }
    fun onlyAdminsEdit(on: Boolean) = act(null) { repo.updateGroup(id, onlyAdminsEdit = on) }
    fun setAdmin(userId: String, admin: Boolean) = act(if (admin) "Now an admin" else "No longer an admin") { repo.setMemberRole(id, userId, admin) }
    fun remove(userId: String) = act("Removed from the group") { repo.removeMember(id, userId) }
    fun clear() = act("Chat cleared") { repo.clearChat(id) }
    fun delete() = act(null) { repo.deleteChatForMe(id); _state.update { it.copy(gone = true) } }
    fun leave() = act(null) { repo.leave(id); _state.update { it.copy(gone = true) } }
    fun messageShown() = _state.update { it.copy(message = null) }

    private fun act(done: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (done != null) _state.update { it.copy(message = done) }
                load()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(id: String, onBack: () -> Unit, onAddPeople: () -> Unit, onMessage: (String) -> Unit, onGone: () -> Unit) {
    val container = appContainer()
    val vm: GroupInfoViewModel = viewModel { GroupInfoViewModel(id, container.chatRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val online by container.presence.online.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<String?>(null) }   // "name" or "about"
    var member by remember { mutableStateOf<MemberRow?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(s.gone) { if (s.gone) onGone() }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    val info = s.info
    val admin = vm.isAdmin
    Box(Modifier.fillMaxSize().islandPage()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Text("Group info", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp))
            }
            if (s.loading && info == null) { SkeletonCards(3, Modifier.padding(top = 8.dp)); return@Column }
            if (info == null) return@Column
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), modifier = Modifier.navigationBarsPadding()) {
                item(key = "head") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        GroupAvatar(88.dp)
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(info.title ?: "Group", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                            if (vm.canEditInfo) TopBarButton(Icons.Rounded.Edit, "Edit group name", { editing = "name" })
                        }
                        Text("Group · ${s.members.size} members", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item(key = "about") {
                    Column(
                        Modifier.fillMaxWidth().islandCard().background(MaterialTheme.colorScheme.surface)
                            .clickable(enabled = vm.canEditInfo) { editing = "about" }.padding(16.dp),
                    ) {
                        Text("About", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            info.description?.ifBlank { null } ?: if (vm.canEditInfo) "Add a group description" else "No description",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (info.description.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
                if (admin) item(key = "settings") {
                    Column(Modifier.fillMaxWidth().islandCard().background(MaterialTheme.colorScheme.surface).padding(vertical = 8.dp)) {
                        Text("Group settings", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        SwitchRow("Only admins can send messages", info.onlyAdminsSend, vm::onlyAdminsSend)
                        SwitchRow("Only admins can edit name and description", info.onlyAdminsEdit, vm::onlyAdminsEdit)
                    }
                    Spacer(Modifier.height(16.dp))
                }
                item(key = "members-title") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${s.members.size} members", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (admin) TextButton(onClick = onAddPeople) {
                            Icon(Icons.Rounded.GroupAdd, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add people")
                        }
                    }
                }
                items(s.members, key = { it.userId }) { m ->
                    val p = m.profile
                    val me = m.userId == vm.myId
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = !me) { member = m }.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            Avatar(p?.avatarUrl, p?.fullName ?: "?", 44.dp)
                            if (m.userId in online) Box(
                                Modifier.align(Alignment.BottomEnd).size(12.dp).background(MaterialTheme.colorScheme.background, CircleShape)
                                    .padding(2.dp).background(androidx.compose.ui.graphics.Color(0xFF2EB872), CircleShape),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (me) "You" else p?.fullName ?: "Islander", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = if (m.userId in online) "online" else listOfNotNull(p?.username?.let { "@$it" }, p?.village).joinToString(" · ").ifBlank { null }
                            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (m.role == "admin") Text(
                            "Admin", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                item(key = "danger") {
                    Spacer(Modifier.height(16.dp))
                    Column(Modifier.fillMaxWidth().islandCard().background(MaterialTheme.colorScheme.surface).padding(vertical = 4.dp)) {
                        SheetAction(Icons.Rounded.DeleteSweep, "Clear chat history", { dialog = "clear" })
                        SheetAction(Icons.Rounded.Delete, "Delete chat", { dialog = "delete" }, danger = true)
                        SheetAction(Icons.AutoMirrored.Rounded.ExitToApp, "Exit group", { dialog = "leave" }, danger = true)
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }

    member?.let { m ->
        val name = m.profile?.fullName?.substringBefore(' ') ?: "them"
        ModalBottomSheet(onDismissRequest = { member = null }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(m.profile?.avatarUrl, m.profile?.fullName ?: "?", 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(m.profile?.fullName ?: "Islander", style = MaterialTheme.typography.titleMedium)
                }
                SheetAction(Icons.AutoMirrored.Rounded.Chat, "Message $name", { member = null; onMessage(m.userId) })
                if (admin) {
                    if (m.role == "admin") SheetAction(Icons.Rounded.RemoveModerator, "Dismiss as admin", { member = null; vm.setAdmin(m.userId, false) })
                    else SheetAction(Icons.Rounded.AdminPanelSettings, "Make group admin", { member = null; vm.setAdmin(m.userId, true) })
                    SheetAction(Icons.Rounded.PersonRemove, "Remove $name", { member = null; dialog = "remove:" + m.userId }, danger = true)
                }
            }
        }
    }
    editing?.let { field ->
        var text by remember(field) { mutableStateOf(if (field == "name") info?.title.orEmpty() else info?.description.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (field == "name") "Group name" else "Group description") },
            text = {
                OutlinedTextField(
                    text, { text = it.take(if (field == "name") 80 else 500) },
                    singleLine = field == "name", minLines = if (field == "name") 1 else 3,
                    supportingText = { Text("${text.length}/${if (field == "name") 80 else 500}") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(enabled = field != "name" || text.isNotBlank(), onClick = {
                    editing = null
                    if (field == "name") vm.rename(text) else vm.describe(text)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
    when (val d = dialog) {
        "clear" -> ConfirmDialog("Clear chat history?", "All messages are removed for you. Others keep their copy.", "Clear", vm::clear, { dialog = null })
        "delete" -> ConfirmDialog("Delete this chat?", "Its history is removed for you and it leaves your chat list. You stay in the group.", "Delete", vm::delete, { dialog = null })
        "leave" -> ConfirmDialog("Exit \"${info?.title ?: "group"}\"?", "You'll stop getting its messages. An admin will need to add you again to rejoin.", "Exit", vm::leave, { dialog = null })
        null -> {}
        else -> if (d.startsWith("remove:")) {
            val uid = d.removePrefix("remove:")
            val n = s.members.firstOrNull { it.userId == uid }?.profile?.fullName ?: "this person"
            ConfirmDialog("Remove $n?", "They'll stop getting this group's messages.", "Remove", { vm.remove(uid) }, { dialog = null })
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onChange(!checked) }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

