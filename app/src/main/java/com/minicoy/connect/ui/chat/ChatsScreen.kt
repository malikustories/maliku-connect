package com.minicoy.connect.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import com.minicoy.connect.ui.components.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.IslandChip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import com.minicoy.connect.ui.components.IslandFab
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.motion.revealOnce
import com.minicoy.connect.ui.motion.rememberRevealTracker
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.motion.WaveHeader
import com.minicoy.connect.ui.components.OfflineBanner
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minicoy.connect.data.model.ConversationSummary
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.components.TabScaffold
import com.minicoy.connect.ui.components.timeAgo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
    vm: ChatListViewModel,
    myId: String,
    onOpen: (String) -> Unit,
    onNewChat: () -> Unit,
    onNewGroup: () -> Unit,
) {
    val reveal = rememberRevealTracker()
    val s by vm.state.collectAsStateWithLifecycle()
    val online by appContainer().presence.online.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var actionsFor by remember { mutableStateOf<ConversationSummary?>(null) }
    var confirm by remember { mutableStateOf<Pair<String, ConversationSummary>?>(null) }
    var muting by remember { mutableStateOf<ConversationSummary?>(null) }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    val visible = s.visible

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), modifier = Modifier.fillMaxSize()) {
                item(key = "header") {
                    Column(Modifier.padding(top = 16.dp, bottom = 12.dp)) {
                        WaveHeader(
                            "Chats",
                            thing = com.minicoy.connect.ui.three.Thing.Chat,
                            subtitle = when (s.totalUnread) {
                                0 -> "Talk with neighbours"
                                1 -> "1 unread message"
                                else -> "${s.totalUnread} unread messages"
                            },
                            trailing = {
                                IconButton(
                                    onClick = onNewGroup,
                                    colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                                        containerColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f),
                                        contentColor = androidx.compose.ui.graphics.Color.White,
                                    ),
                                ) { Icon(Icons.Rounded.GroupAdd, contentDescription = "New group") }
                            },
                        )
                    }
                }
                if (s.error != null && s.items.isNotEmpty()) item(key = "offline") { OfflineBanner() }
                if (s.items.isNotEmpty()) item(key = "tools") {
                    Column(Modifier.padding(bottom = 4.dp)) {
                        OutlinedTextField(
                            value = s.query, onValueChange = vm::setQuery, singleLine = true,
                            placeholder = { Text("Search chats") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            trailingIcon = { if (s.query.isNotEmpty()) IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Rounded.Close, "Clear search") } },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(ChatFilter.entries, key = { it.name }) { f ->
                                val count = when (f) {
                                    ChatFilter.Archived -> s.archivedCount
                                    ChatFilter.Unread -> s.items.count { !it.archived && it.shownUnread > 0 }
                                    else -> 0
                                }
                                IslandChip(
                                    label = if (count > 0) "${f.label} ($count)" else f.label,
                                    selected = s.filter == f,
                                    onClick = { vm.setFilter(f) },
                                )
                            }
                        }
                    }
                }
                when {
                    s.loading -> item(key = "loading") {
                        SkeletonCards(4)
                    }
                    s.error != null && s.items.isEmpty() -> item(key = "error") {
                        Column(Modifier.padding(horizontal = 24.dp)) {
                            ErrorBanner(s.error)
                            Spacer(Modifier.height(16.dp))
                            SecondaryButton("Try again", vm::refresh)
                        }
                    }
                    s.items.isEmpty() -> item(key = "empty") {
                        Box(Modifier.fillMaxWidth().height(460.dp)) {
                            TabScaffold(
                                title = "",
                                icon = LineIcons.Chat,
                                motion = IconMotion.Bubble,
                                emptyTitle = "No chats yet",
                                emptyBody = "Ask a fisherman about today's catch, or start a group for your village or your boat crew.",
                                ctaLabel = "Start a chat",
                                onCta = onNewChat,
                            )
                        }
                    }
                    visible.isEmpty() -> item(key = "none") {
                        Text(
                            when {
                                s.query.isNotBlank() -> "No chats match \"${s.query.trim()}\""
                                s.filter == ChatFilter.Unread -> "You're all caught up"
                                s.filter == ChatFilter.Archived -> "No archived chats. Long-press a chat to archive it."
                                s.filter == ChatFilter.Groups -> "No groups yet"
                                else -> "Nothing here"
                            },
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                        )
                    }
                    else -> items(visible, key = { it.id }) { c ->
                        Box(Modifier.animateItem().revealOnce(reveal, c.id).pressScale(0.98f)) {
                            ConversationRow(
                                c, myId, online = c.otherUserId != null && c.otherUserId in online,
                                onClick = { onOpen(c.id) }, onLongClick = { actionsFor = c },
                            )
                        }
                    }
                }
            }
        }
        IslandFab("New chat", Icons.Rounded.Edit, onNewChat, visible = !s.loading && s.items.isNotEmpty())
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }

    actionsFor?.let { c ->
        ModalBottomSheet(onDismissRequest = { actionsFor = null }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
                Text(c.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                if (!c.archived) SheetAction(Icons.Rounded.PushPin, if (c.pinned) "Unpin" else "Pin to top", { actionsFor = null; vm.pin(c) })
                SheetAction(Icons.Rounded.Archive, if (c.archived) "Unarchive" else "Archive", { actionsFor = null; vm.archive(c) })
                SheetAction(Icons.Rounded.NotificationsOff, if (c.muted) "Unmute" else "Mute", {
                    actionsFor = null; if (c.muted) vm.mute(c, 0) else muting = c
                })
                SheetAction(Icons.Rounded.MarkChatUnread, if (c.shownUnread > 0) "Mark as read" else "Mark as unread", { actionsFor = null; vm.toggleUnread(c) })
                SheetAction(Icons.Rounded.DeleteSweep, "Clear chat history", { actionsFor = null; confirm = "clear" to c })
                SheetAction(Icons.Rounded.Delete, "Delete chat", { actionsFor = null; confirm = "delete" to c }, danger = true)
                if (c.isGroup) SheetAction(Icons.AutoMirrored.Rounded.ExitToApp, "Exit group", { actionsFor = null; confirm = "leave" to c }, danger = true)
            }
        }
    }
    muting?.let { c -> MuteDialog(onPick = { vm.mute(c, it) }, onDismiss = { muting = null }) }
    confirm?.let { (what, c) ->
        when (what) {
            "clear" -> ConfirmDialog("Clear chat history?", "All messages in \"${c.displayName}\" are removed for you. Others keep their copy.", "Clear", { vm.clear(c) }, { confirm = null })
            "delete" -> ConfirmDialog(
                "Delete this chat?",
                "Its history is removed for you and it leaves your list until someone writes again." + if (c.isGroup) " You stay in the group." else "",
                "Delete", { vm.delete(c) }, { confirm = null },
            )
            else -> ConfirmDialog("Exit \"${c.displayName}\"?", "You'll stop getting its messages.", "Exit", { vm.leave(c) }, { confirm = null })
        }
    }
}

@Composable
fun GroupAvatar(size: Dp) {
    Box(
        Modifier.size(size).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Groups, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size / 2))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(c: ConversationSummary, myId: String, online: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val count = c.shownUnread
    val unread = count > 0
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 72.dp)
            .clip(RoundedCornerShape(20.dp))
            // Unread chats sit on a faint lagoon wash so they stand out at a glance.
            .background(if (unread && !c.muted) MaterialTheme.colorScheme.primary.copy(alpha = 0.07f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Chat options")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            if (c.isGroup) GroupAvatar(52.dp) else Avatar(c.otherAvatar, c.displayName, 52.dp)
            if (online) Box(
                Modifier.align(Alignment.BottomEnd).size(14.dp).background(MaterialTheme.colorScheme.background, CircleShape)
                    .padding(2.dp).background(Color(0xFF2EB872), CircleShape),
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (c.muted) Icon(Icons.Rounded.NotificationsOff, "Muted", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp).size(16.dp))
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(
                    timeAgo(c.lastAt ?: c.lastMessageAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unread && !c.muted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listPreview(c, myId),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (unread) FontWeight.SemiBold else null,
                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (c.pinned && !c.archived) Icon(Icons.Rounded.PushPin, "Pinned", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp).size(16.dp))
                if (unread) {
                    Spacer(Modifier.width(8.dp))
                    UnreadBadge(if (c.markedUnread && c.unread == 0) null else count, muted = c.muted)
                }
            }
        }
    }
}

@Composable
fun UnreadBadge(count: Int?, muted: Boolean = false) {
    val bg = if (muted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.primary
    if (count == null) {
        // Marked as unread: just a dot.
        Box(Modifier.size(14.dp).background(bg, CircleShape))
        return
    }
    Box(
        Modifier.heightIn(min = 24.dp).background(bg, CircleShape).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}
