package com.minicoy.connect.ui.chat

import com.minicoy.connect.ui.sea.islandPage
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import com.minicoy.connect.ui.components.DropdownMenu
import com.minicoy.connect.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.model.ChatMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.components.TopBarButton
import com.minicoy.connect.ui.feed.ReportDialog
import com.minicoy.connect.ui.motion.SkeletonCards
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface ChatRow {
    val key: String
    data class Day(val label: String) : ChatRow { override val key = "day-$label" }
    data class Bubble(val b: BubbleModel) : ChatRow { override val key = b.m.msg.id }
}

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/** Oldest-first messages → rows with day separators, sender names (groups) and grouped timestamps. */
private fun buildRows(s: ChatViewModel.State, vm: ChatViewModel): List<ChatRow> {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val rows = mutableListOf<ChatRow>()
    var lastDay: LocalDate? = null
    val people = s.people
    val byId = s.messages.associateBy { it.msg.id }
    s.messages.forEachIndexed { i, m ->
        val day = m.instant.atZone(zone).toLocalDate()
        if (day != lastDay) {
            rows += ChatRow.Day(
                when (day) {
                    today -> "Today"
                    today.minusDays(1) -> "Yesterday"
                    else -> m.instant.atZone(zone).format(dayFmt)
                }
            )
            lastDay = day
        }
        val prev = s.messages.getOrNull(i - 1)
        val next = s.messages.getOrNull(i + 1)
        val sameAsPrev = prev != null && prev.msg.senderId == m.msg.senderId && prev.instant.atZone(zone).toLocalDate() == day
        val sameAsNext = next != null && next.msg.senderId == m.msg.senderId &&
            next.instant.atZone(zone).toLocalDate() == day &&
            java.time.Duration.between(m.instant, next.instant).toMinutes() < 5
        val mine = m.msg.senderId == vm.myId
        val quote = m.msg.replyTo?.let { byId[it]?.msg ?: s.quoted[it] }
        rows += ChatRow.Bubble(
            BubbleModel(
                m = m, mine = mine,
                showName = s.isGroup && !mine && !sameAsPrev,
                showTime = !sameAsNext,
                sender = people[m.msg.senderId],
                quote = quote,
                // A reply whose original we couldn't load (deleted, cleared or unsent).
                quoteMissing = m.msg.replyTo != null && quote == null && !m.pending,
                quoteSender = quote?.let { if (it.senderId == vm.myId) "You" else people[it.senderId]?.fullName ?: "Someone" },
                reactions = s.reactions[m.msg.id].orEmpty(),
                receipt = if (mine) vm.receipt(m, s.members) else Receipt.Sent,
                highlighted = s.highlight == m.msg.id,
            )
        )
    }
    return rows
}

private val quickReplies = listOf("Assalamu alaikum", "Is it available today?", "What's the price?", "Thank you!")

@Composable
fun ChatScreen(id: String, onBack: () -> Unit, onGroupInfo: () -> Unit, onOpenUser: (String) -> Unit = {}) {
    val container = appContainer()
    val vm: ChatViewModel = viewModel {
        ChatViewModel(id, container.chatRepository, container.feedRepository, container.presence)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val voice = rememberVoicePlayer { vm.showMessage("Couldn\u2019t play that voice message. Check your connection and try again.") }

    var menu by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<UiMessage?>(null) }
    var forwarding by remember { mutableStateOf<ChatMessage?>(null) }
    var info by remember { mutableStateOf<UiMessage?>(null) }
    var viewing by remember { mutableStateOf<ChatMessage?>(null) }
    var confirmUnsend by remember { mutableStateOf<ChatMessage?>(null) }
    var confirmDeleteForMe by remember { mutableStateOf<ChatMessage?>(null) }
    var reportingMessage by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }  // clear, delete, leave, block, report, mute

    // While this chat is open, its new messages don't count as unread.
    DisposableEffect(id) {
        container.chatRepository.openConversation.value = id
        onDispose { if (container.chatRepository.openConversation.value == id) container.chatRepository.openConversation.value = null }
    }
    // Voice notes stop when the app goes to the background.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { voice.release() }
    LaunchedEffect(s.gone) { if (s.gone) onBack() }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    val rows = remember(s.messages, s.members, s.reactions, s.quoted, s.highlight, s.isGroup) { buildRows(s, vm).asReversed() }

    // Newest message arrives at index 0 (reverse layout): stay pinned to the bottom if we were already there.
    LaunchedEffect(s.messages.lastOrNull()?.msg?.id) {
        if (listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0)
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 5
        }.distinctUntilChanged().filter { it }.collect { vm.loadOlder() }
    }
    LaunchedEffect(s.jumpTick) {
        val target = s.highlight ?: return@LaunchedEffect
        val idx = rows.indexOfFirst { it.key == target }
        if (idx >= 0) listState.animateScrollToItem(idx, scrollOffset = -200)
    }
    val showJumpDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 6 } }

    val other = vm.otherPerson
    val title = if (s.isGroup) s.info?.title ?: "Group" else other?.fullName?.ifBlank { null } ?: "Chat"
    val subtitle = when {
        s.typing.isNotEmpty() -> if (s.isGroup) s.typing.values.joinToString(", ") + if (s.typing.size == 1) " is typing…" else " are typing…" else "typing…"
        s.isGroup -> "${s.members.size} members · tap for group info"
        other != null && other.id in online -> "online"
        else -> lastSeenLabel(other?.lastSeenAt) ?: other?.village
    }
    val typingNow = s.typing.isNotEmpty()
    val mediaUrl: suspend (String) -> String? = { vm.mediaUrl(it) }

    CompositionLocalProvider(LocalVoicePlayer provides voice) {
        Box(Modifier.fillMaxSize().islandPage()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                // ---------------------------------------------------- header
                if (s.searchOpen) {
                    SearchHeader(s.searchQuery, vm::onSearch, onClose = { vm.openSearch(false) })
                } else Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(
                            enabled = s.isGroup || other != null,
                            onClickLabel = if (s.isGroup) "Group info" else "View profile",
                        ) { if (s.isGroup) onGroupInfo() else other?.let { onOpenUser(it.id) } }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            if (s.isGroup) GroupAvatar(40.dp) else Avatar(other?.avatarUrl, title, 40.dp)
                            if (!s.isGroup && other != null && other.id in online) Box(
                                Modifier.align(Alignment.BottomEnd).size(12.dp)
                                    .background(MaterialTheme.colorScheme.surface, CircleShape).padding(2.dp)
                                    .background(Color(0xFF2EB872), CircleShape),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (subtitle != null) Text(
                                subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (typingNow || subtitle == "online") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = { vm.openSearch(true) }) { Icon(Icons.Rounded.Search, contentDescription = "Search messages") }
                    if (s.info != null) Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (s.isGroup) DropdownMenuItem(text = { Text("Group info") }, leadingIcon = { Icon(Icons.Rounded.Info, null) },
                                onClick = { menu = false; onGroupInfo() })
                            DropdownMenuItem(text = { Text("Mute") }, leadingIcon = { Icon(Icons.Rounded.NotificationsOff, null) },
                                onClick = { menu = false; dialog = "mute" })
                            DropdownMenuItem(text = { Text("Clear chat history") }, leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) },
                                onClick = { menu = false; dialog = "clear" })
                            DropdownMenuItem(text = { Text("Delete chat") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                onClick = { menu = false; dialog = "delete" })
                            if (s.isGroup) {
                                DropdownMenuItem(text = { Text("Exit group") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ExitToApp, null) },
                                    onClick = { menu = false; dialog = "leave" })
                            } else if (other != null) {
                                DropdownMenuItem(
                                    text = { Text(if (s.blocked) "Unblock" else "Block") }, leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                    onClick = { menu = false; if (s.blocked) vm.toggleBlock() else dialog = "block" },
                                )
                                DropdownMenuItem(text = { Text("Report") }, leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                                    onClick = { menu = false; dialog = "report" })
                            }
                        }
                    }
                }

                // ---------------------------------------------------- messages
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        s.loading && s.messages.isEmpty() -> SkeletonCards(4, Modifier.padding(top = 8.dp))
                        s.error != null && s.messages.isEmpty() -> Column(Modifier.padding(24.dp)) {
                            ErrorBanner(s.error)
                            Spacer(Modifier.height(16.dp))
                            SecondaryButton("Try again", vm::load)
                        }
                        s.messages.isEmpty() -> EmptyChat(
                            name = if (s.isGroup) title else other?.fullName?.substringBefore(' ') ?: "them",
                            isGroup = s.isGroup,
                            enabled = vm.canSend,
                            onQuick = { vm.send(it) },
                        )
                        else -> LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (typingNow) item(key = "typing") { TypingBubble(Modifier.animateItem()) }
                            items(rows, key = { it.key }, contentType = { if (it is ChatRow.Day) 0 else 1 }) { row ->
                                when (row) {
                                    is ChatRow.Day -> DaySeparator(row.label)
                                    is ChatRow.Bubble -> Box(Modifier.animateItem()) {
                                        MessageBubble(
                                            b = row.b,
                                            myId = vm.myId,
                                            mediaUrl = mediaUrl,
                                            onLongPress = { selected = row.b.m },
                                            onReply = { if (vm.canSend) vm.replyTo(row.b.m.msg) },
                                            onQuoteClick = vm::jumpTo,
                                            onOpenImage = { viewing = it },
                                            onOpenFile = { m -> m.attachmentPath?.let { p -> vm.mediaUrl(p) { url -> ChatFiles.open(context, url, m.attachmentMime) } } },
                                            onReactionTap = { e -> vm.react(row.b.m.msg, e) },
                                        )
                                    }
                                }
                            }
                            if (s.loadingOlder) item(key = "older") {
                                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        showJumpDown, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut(),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                    ) {
                        SmallFloatingActionButton(
                            onClick = { scope.launch { listState.animateScrollToItem(0) } },
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Jump to latest") }
                    }
                    // Search results float over the conversation.
                    if (s.searchOpen && s.searchQuery.trim().length >= 2) SearchResults(s, vm)
                }

                // ---------------------------------------------------- composer
                when {
                    s.blocked -> Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("You blocked ${other?.fullName?.substringBefore(' ') ?: "this person"}.",
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = vm::toggleBlock) { Text("Unblock") }
                    }
                    s.info != null && !vm.canSend -> Text(
                        "Only admins can send messages in this group.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 24.dp, vertical = 18.dp),
                    )
                    s.info != null -> ChatComposer(
                        value = s.input,
                        onValueChange = vm::onInput,
                        replyTo = s.replyTo,
                        replyName = s.replyTo?.let { if (it.senderId == vm.myId) "yourself" else s.people[it.senderId]?.fullName?.substringBefore(' ') },
                        editing = s.editing,
                        onCancelReply = { vm.replyTo(null) },
                        onCancelEdit = vm::cancelEdit,
                        onSend = { vm.send() },
                        onFile = { f, caption -> vm.sendFile(f, caption) },
                        onError = vm::showMessage,
                    )
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp))
        }
    }

    // ---------------------------------------------------------------- sheets and dialogs
    selected?.let { m ->
        val msg = m.msg
        val mine = msg.senderId == vm.myId
        MessageActionsSheet(
            message = msg,
            mine = mine,
            myReaction = s.reactions[msg.id]?.get(vm.myId),
            canEdit = vm.canEdit(msg) && vm.canSend,
            onDismiss = { selected = null },
            onReact = { vm.react(msg, it); selected = null },
            onReply = { vm.replyTo(msg); selected = null },
            onCopy = { clipboard.setText(AnnotatedString(msg.body)); selected = null; vm.showMessage("Copied") },
            onForward = { forwarding = msg; selected = null },
            onEdit = { vm.startEdit(msg); selected = null },
            onInfo = { info = m; selected = null },
            onDeleteForMe = { confirmDeleteForMe = msg; selected = null },
            onUnsend = { confirmUnsend = msg; selected = null },
            onReport = { reportingMessage = msg.id; selected = null },
        )
    }
    forwarding?.let { m ->
        ForwardSheet(container.chatRepository, id, onDismiss = { forwarding = null }, onSend = { targets -> forwarding = null; vm.forward(m, targets) })
    }
    info?.let { m -> MessageInfoDialog(vm.readers(m), onDismiss = { info = null }) }
    viewing?.let { m ->
        m.attachmentPath?.let { p -> ImageViewer(p, m.body, mediaUrl, onDismiss = { viewing = null }) }
    }
    confirmUnsend?.let { m ->
        ConfirmDialog(
            "Unsend for everyone?",
            "This message${if (m.hasAttachment) " and its file" else ""} will be removed for everyone in the chat. This can't be undone.",
            "Unsend", onConfirm = { vm.unsend(m) }, onDismiss = { confirmUnsend = null },
        )
    }
    confirmDeleteForMe?.let { m ->
        ConfirmDialog(
            "Delete for me?",
            "It disappears from your chat only. Others still see it.",
            "Delete", onConfirm = { vm.deleteForMe(m) }, onDismiss = { confirmDeleteForMe = null },
        )
    }
    reportingMessage?.let { mid ->
        ReportDialog(title = "Report this message", onDismiss = { reportingMessage = null },
            onReport = { reportingMessage = null; vm.reportMessage(mid, it) })
    }
    val firstName = other?.fullName?.substringBefore(' ') ?: "this person"
    when (dialog) {
        "mute" -> MuteDialog(onPick = vm::mute, onDismiss = { dialog = null })
        "clear" -> ConfirmDialog(
            "Clear chat history?",
            "All messages in this chat will be removed from your phone and account. Others keep their copy.",
            "Clear", onConfirm = vm::clearChat, onDismiss = { dialog = null },
        )
        "delete" -> ConfirmDialog(
            "Delete this chat?",
            if (s.isGroup) "Its history is removed for you and it leaves your chat list. You stay in the group; it comes back if someone writes."
            else "Its history is removed for you and it leaves your chat list. $firstName keeps their copy.",
            "Delete", onConfirm = vm::deleteChat, onDismiss = { dialog = null },
        )
        "leave" -> ConfirmDialog(
            "Exit \"$title\"?",
            "You'll stop getting its messages. An admin will need to add you again to rejoin.",
            "Exit", onConfirm = vm::leave, onDismiss = { dialog = null },
        )
        "block" -> ConfirmDialog(
            "Block $firstName?",
            "They won't be able to message you, and you won't see their posts. They aren't told.",
            "Block", onConfirm = vm::toggleBlock, onDismiss = { dialog = null },
        )
        "report" -> ReportDialog(title = "Report $firstName", onDismiss = { dialog = null },
            onReport = { dialog = null; vm.reportPerson(it) })
    }
}

@Composable
private fun SearchHeader(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Close search", onClose)
        TextField(
            value = query, onValueChange = onQuery, singleLine = true,
            placeholder = { Text("Search this chat") },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.weight(1f).focusRequester(focus),
        )
        if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") }
    }
}

@Composable
private fun SearchResults(s: ChatViewModel.State, vm: ChatViewModel) {
    val people = s.people
    Column(Modifier.fillMaxSize().islandPage()) {
        when {
            s.searching && s.searchResults.isEmpty() -> SkeletonCards(3, Modifier.padding(top = 8.dp), withAvatar = false)
            s.searchResults.isEmpty() -> Text(
                "No messages match \"${s.searchQuery.trim()}\"",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
            else -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(s.searchResults, key = { it.id }) { m ->
                    val who = if (m.senderId == vm.myId) "You" else people[m.senderId]?.fullName ?: "Someone"
                    val at = com.minicoy.connect.ui.components.parseTimestamp(m.createdAt)
                        ?.atZoneSameInstant(ZoneId.systemDefault())?.format(DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)).orEmpty()
                    Column(
                        Modifier.fillMaxWidth().clickable { vm.jumpTo(m.id) }.padding(horizontal = 24.dp, vertical = 12.dp),
                    ) {
                        Row {
                            Text(who, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            Text(at, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(highlightMatch(m.body, s.searchQuery.trim()), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun highlightMatch(text: String, q: String): AnnotatedString {
    val color = MaterialTheme.colorScheme.primary
    return androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        if (q.isNotEmpty()) {
            var i = text.indexOf(q, ignoreCase = true)
            while (i >= 0) {
                addStyle(androidx.compose.ui.text.SpanStyle(color = color, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), i, i + q.length)
                i = text.indexOf(q, i + q.length, ignoreCase = true)
            }
        }
    }
}

@Composable
private fun TypingBubble(modifier: Modifier = Modifier) {
    val t = com.minicoy.connect.ui.motion.rememberIdleTime()
    Box(modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp)) {
        Row(
            Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .semantics(mergeDescendants = true) { contentDescription = "Someone is typing" },
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val dot = MaterialTheme.colorScheme.onSurfaceVariant
            repeat(3) { i ->
                Box(
                    Modifier.size(7.dp).graphicsLayer {
                        val p = ((t.value * 1.6f - i * 0.18f) % 1f + 1f) % 1f
                        val lift = if (p < 0.5f) kotlin.math.sin(p * 2 * Math.PI).toFloat() else 0f
                        translationY = -lift * 5.dp.toPx()
                        alpha = 0.45f + 0.55f * lift
                    }.background(dot, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun DaySeparator(label: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.background(MaterialTheme.colorScheme.surface, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyChat(name: String, isGroup: Boolean, enabled: Boolean, onQuick: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.WavingHand, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(12.dp))
        Text(if (isGroup) "Welcome to $name" else "Say salaam to $name", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "Send a message, a photo, a document or a voice note.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (enabled) {
            Spacer(Modifier.height(24.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quickReplies.forEach { q ->
                    Box(
                        Modifier.heightIn(min = 40.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f), CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), CircleShape)
                            .clickable { onQuick(q) }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(q, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
