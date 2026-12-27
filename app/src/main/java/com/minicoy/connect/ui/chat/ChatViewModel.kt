package com.minicoy.connect.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.ChatRepository
import com.minicoy.connect.data.ConversationEvent
import com.minicoy.connect.data.FeedRepository
import com.minicoy.connect.data.OutgoingFile
import com.minicoy.connect.data.PresenceHub
import com.minicoy.connect.data.TypingSignal
import com.minicoy.connect.data.model.ChatMessage
import com.minicoy.connect.data.model.ConversationInfo
import com.minicoy.connect.data.model.MemberRow
import com.minicoy.connect.data.model.MessageKind
import com.minicoy.connect.data.model.Person
import com.minicoy.connect.data.model.Reaction
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.components.parseTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

/** A message on screen. Pending ones were just sent and are waiting for the server. */
data class UiMessage(val msg: ChatMessage, val pending: Boolean = false) {
    val instant: Instant = parseTimestamp(msg.createdAt)?.toInstant() ?: Instant.now()
}

private fun merge(a: List<UiMessage>, b: List<UiMessage>): List<UiMessage> =
    (a + b).distinctBy { it.msg.id }.sortedWith(compareBy<UiMessage> { it.pending }.thenBy { it.instant }.thenBy { it.msg.id })

/**
 * A chat after a while away. [page] is the newest page now, [had] the messages there were before it
 * was fetched: only those can have been unsent meanwhile, anything else arrived during the fetch.
 * Pages further back are kept, unless so much came in that there would be a hole before them.
 */
internal fun List<UiMessage>.caughtUp(page: List<ChatMessage>, had: Set<String>, pageSize: Int): List<UiMessage> {
    val fresh = page.map { UiMessage(it) }
    val oldest = fresh.minOfOrNull { it.instant }
    val older = page.size >= pageSize && joins(page)
    return merge(fresh, filter { it.pending || it.msg.id !in had || (older && oldest != null && it.instant < oldest) })
}

/** Whether [page] and these messages overlap, so nothing is missing between them. */
internal fun List<UiMessage>.joins(page: List<ChatMessage>): Boolean {
    val ids = page.mapTo(HashSet()) { it.id }
    return any { it.msg.id in ids }
}

/** How far a message of mine has got. */
enum class Receipt { Sending, Sent, Read }

class ChatViewModel(
    private val id: String,
    private val repo: ChatRepository,
    private val feedRepo: FeedRepository,
    private val presence: PresenceHub,
) : ViewModel() {

    data class State(
        val info: ConversationInfo? = null,
        val members: Map<String, MemberRow> = emptyMap(),
        val messages: List<UiMessage> = emptyList(),
        /** Originals quoted by replies that aren't in the loaded pages. */
        val quoted: Map<String, ChatMessage> = emptyMap(),
        /** messageId -> (userId -> emoji) */
        val reactions: Map<String, Map<String, String>> = emptyMap(),
        val loading: Boolean = true,
        val loadingOlder: Boolean = false,
        val endReached: Boolean = false,
        val input: String = "",
        val replyTo: ChatMessage? = null,
        val editing: ChatMessage? = null,
        val sendingFiles: Int = 0,
        val error: String? = null,
        val message: String? = null,
        val blocked: Boolean = false,
        val gone: Boolean = false,
        /** userId -> name, for people typing right now. */
        val typing: Map<String, String> = emptyMap(),
        val searchOpen: Boolean = false,
        val searchQuery: String = "",
        val searchResults: List<ChatMessage> = emptyList(),
        val searching: Boolean = false,
        val highlight: String? = null,
        /** Bumped to ask the screen to scroll to [highlight]. */
        val jumpTick: Int = 0,
    ) {
        val isGroup get() = info?.isGroup == true
        val people: Map<String, Person> get() = members.mapNotNull { (k, v) -> v.profile?.let { k to it } }.toMap()
    }

    val myId: String = repo.myId
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    val online: StateFlow<Set<String>> = presence.online

    private val typingLink = repo.TypingLink(id)
    private var lastTypingSent = 0L
    private val typingExpiry = HashMap<String, Job>()
    private var searchJob: Job? = null

    val myRole: String get() = _state.value.members[myId]?.role ?: "member"
    val isAdmin get() = myRole == "admin"
    val canSend: Boolean
        get() = _state.value.let { s -> !s.blocked && s.info != null && (!(s.info.onlyAdminsSend && s.isGroup) || isAdmin) }

    val otherPerson: Person?
        get() = _state.value.let { s -> if (s.isGroup) null else s.members.values.firstOrNull { it.userId != myId }?.profile }

    init {
        load()
        viewModelScope.launch { repo.conversationEvents(id).collect(::onEvent) }
        viewModelScope.launch { typingLink.signals().collect(::onTyping) }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                // In a scope of its own, so losing the signal ends in the message below and not in a crash.
                var i: ConversationInfo? = null
                var rows: List<MemberRow> = emptyList()
                var page: List<ChatMessage> = emptyList()
                var blockedIds: Set<String> = emptySet()
                coroutineScope {
                    val info = async { repo.conversation(id) }
                    val members = async { repo.memberRows(id) }
                    val msgs = async { repo.messages(id) }
                    val blocked = async { runCatching { repo.blockedIds() }.getOrDefault(emptySet()) }
                    i = info.await(); rows = members.await(); page = msgs.await(); blockedIds = blocked.await()
                }
                val found = i
                if (found == null) { _state.update { it.copy(gone = true) }; return@launch }
                val m = rows.associateBy { it.userId }
                _state.update { s ->
                    val known = page.map { it.id }.toSet()
                    s.copy(
                        info = found,
                        members = m,
                        messages = merge(page.map { UiMessage(it) }, s.messages.filter { it.pending || it.msg.id !in known }),
                        endReached = page.size < ChatRepository.PAGE_SIZE,
                        blocked = !found.isGroup && m.keys.any { it != myId && it in blockedIds },
                    )
                }
                loadExtras(page)
                markRead()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    /** Reactions for a page, and the originals of any replies we don't have yet. */
    private suspend fun loadExtras(page: List<ChatMessage>) {
        if (page.isEmpty()) return
        runCatching { repo.reactionsFor(page.map { it.id }) }.onSuccess { list ->
            _state.update { s -> s.copy(reactions = s.reactions + groupReactions(list, page.map { it.id })) }
        }
        val missing = page.mapNotNull { it.replyTo }.filter { r ->
            _state.value.messages.none { it.msg.id == r } && r !in _state.value.quoted
        }.toSet()
        if (missing.isNotEmpty()) runCatching { repo.messagesById(missing) }.onSuccess { found ->
            _state.update { s -> s.copy(quoted = s.quoted + found.associateBy { it.id }) }
        }
    }

    private fun groupReactions(list: List<Reaction>, ids: List<String>): Map<String, Map<String, String>> {
        val by = list.groupBy { it.messageId }.mapValues { (_, rs) -> rs.associate { it.userId to it.emoji } }
        return ids.associateWith { by[it].orEmpty() }
    }

    fun loadOlder() {
        val s = _state.value
        if (s.loadingOlder || s.endReached || s.loading) return
        val oldest = s.messages.firstOrNull { !it.pending } ?: return
        viewModelScope.launch {
            _state.update { it.copy(loadingOlder = true) }
            try {
                val page = repo.messages(id, before = oldest.msg)
                _state.update { st ->
                    st.copy(messages = merge(page.map { UiMessage(it) }, st.messages), endReached = page.size < ChatRepository.PAGE_SIZE)
                }
                loadExtras(page)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            } finally {
                _state.update { it.copy(loadingOlder = false) }
            }
        }
    }

    // ------------------------------------------------------------------ live events

    private fun onEvent(e: ConversationEvent) {
        when (e) {
            is ConversationEvent.Inserted -> onIncoming(e.message)
            is ConversationEvent.Updated -> _state.update { s ->
                s.copy(
                    messages = s.messages.map { if (it.msg.id == e.message.id) it.copy(msg = e.message) else it },
                    quoted = if (e.message.id in s.quoted) s.quoted + (e.message.id to e.message) else s.quoted,
                    editing = if (s.editing?.id == e.message.id) null else s.editing,
                )
            }
            is ConversationEvent.Deleted -> removeLocally(listOf(e.messageId))
            is ConversationEvent.ReactionSet -> _state.update { s ->
                if (s.messages.none { it.msg.id == e.reaction.messageId }) s
                else s.copy(reactions = s.reactions + (e.reaction.messageId to
                    (s.reactions[e.reaction.messageId].orEmpty() + (e.reaction.userId to e.reaction.emoji))))
            }
            is ConversationEvent.ReactionRemoved -> _state.update { s ->
                val cur = s.reactions[e.messageId] ?: return@update s
                s.copy(reactions = s.reactions + (e.messageId to (cur - e.userId)))
            }
            ConversationEvent.MembersChanged -> viewModelScope.launch {
                runCatching { repo.memberRows(id) }.onSuccess { rows ->
                    if (rows.none { it.userId == myId }) _state.update { it.copy(gone = true) }
                    else _state.update { it.copy(members = rows.associateBy { r -> r.userId }) }
                }
            }
            ConversationEvent.InfoChanged -> viewModelScope.launch {
                runCatching { repo.conversation(id) }.onSuccess { i -> if (i != null) _state.update { it.copy(info = i) } }
            }
            ConversationEvent.Missed -> viewModelScope.launch { catchUp() }
        }
    }

    /**
     * The live link was closed while the app was away. Brings the newest page up to date (new,
     * edited and unsent messages, reactions, members) without a spinner or losing older pages.
     */
    private suspend fun catchUp() {
        val had = _state.value.messages.mapTo(HashSet()) { it.msg.id }
        try {
            val info = repo.conversation(id)
            val members = repo.memberRows(id).associateBy { it.userId }
            if (info == null || myId !in members) { _state.update { it.copy(gone = true) }; return }
            val page = repo.messages(id)
            _state.update { s ->
                s.copy(
                    info = info, members = members, error = null,
                    messages = s.messages.caughtUp(page, had, ChatRepository.PAGE_SIZE),
                    endReached = page.size < ChatRepository.PAGE_SIZE || (s.endReached && s.messages.joins(page)),
                )
            }
            loadExtras(page)
            markRead()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // The next message or reopening the chat brings it up to date.
        }
    }

    private fun removeLocally(ids: List<String>) = _state.update { s ->
        if (s.messages.none { it.msg.id in ids } && ids.none { it in s.quoted }) s
        else s.copy(
            messages = s.messages.filterNot { it.msg.id in ids },
            reactions = s.reactions - ids.toSet(),
            quoted = s.quoted - ids.toSet(),
            replyTo = s.replyTo?.takeIf { it.id !in ids },
            editing = s.editing?.takeIf { it.id !in ids },
            input = if (s.editing?.id in ids) "" else s.input,
        )
    }

    private fun onIncoming(m: ChatMessage) {
        _state.update { s ->
            if (s.messages.any { it.msg.id == m.id }) return@update s
            // Our own message echoing back from realtime: swap out the pending copy.
            val pendingIdx = if (m.senderId == myId) s.messages.indexOfFirst {
                it.pending && it.msg.body == m.body && it.msg.kind == m.kind
            } else -1
            val list = if (pendingIdx >= 0) s.messages.toMutableList().apply { removeAt(pendingIdx) } else s.messages
            s.copy(messages = merge(list, listOf(UiMessage(m))), typing = s.typing - m.senderId)
        }
        if (m.replyTo != null) viewModelScope.launch { loadExtras(listOf(m)) }
        if (m.senderId != myId) {
            markRead()
            if (m.senderId !in _state.value.members) viewModelScope.launch {
                runCatching { repo.memberRows(id) }.onSuccess { rows -> _state.update { it.copy(members = rows.associateBy { r -> r.userId }) } }
            }
        }
    }

    private fun onTyping(t: TypingSignal) {
        if (t.userId == myId) return
        typingExpiry.remove(t.userId)?.cancel()
        if (!t.typing) { _state.update { it.copy(typing = it.typing - t.userId) }; return }
        val name = _state.value.people[t.userId]?.fullName?.substringBefore(' ')?.ifBlank { null } ?: t.name.ifBlank { "Someone" }
        _state.update { it.copy(typing = it.typing + (t.userId to name)) }
        typingExpiry[t.userId] = viewModelScope.launch {
            delay(6_000)
            _state.update { it.copy(typing = it.typing - t.userId) }
        }
    }

    private fun markRead() {
        viewModelScope.launch { runCatching { repo.markRead(id) } }
    }

    // ------------------------------------------------------------------ composing

    fun onInput(v: String) {
        _state.update { it.copy(input = v.take(2000)) }
        val now = System.currentTimeMillis()
        if (v.isNotBlank() && now - lastTypingSent > 2_500) {
            lastTypingSent = now
            sendTyping(true)
        } else if (v.isBlank() && lastTypingSent != 0L) {
            lastTypingSent = 0L
            sendTyping(false)
        }
    }

    private fun sendTyping(typing: Boolean) {
        val name = _state.value.people[myId]?.fullName.orEmpty()
        viewModelScope.launch { typingLink.send(TypingSignal(myId, name, typing)) }
    }

    fun replyTo(m: ChatMessage?) = _state.update { it.copy(replyTo = m, editing = null) }

    fun startEdit(m: ChatMessage) = _state.update { it.copy(editing = m, replyTo = null, input = m.body) }
    fun cancelEdit() = _state.update { it.copy(editing = null, input = "") }

    fun canEdit(m: ChatMessage): Boolean {
        if (m.senderId != myId || m.forwarded) return false
        val sent = parseTimestamp(m.createdAt)?.toInstant() ?: return false
        return System.currentTimeMillis() - sent.toEpochMilli() < ChatRepository.EDIT_WINDOW_MS - 60_000
    }

    fun send(text: String = _state.value.input) {
        val s = _state.value
        s.editing?.let { confirmEdit(it, text); return }
        val body = text.trim()
        if (body.isEmpty() || !canSend) return
        val replyTo = s.replyTo
        val temp = UiMessage(
            ChatMessage("local-" + UUID.randomUUID(), id, myId, body, Instant.now().toString(), replyTo = replyTo?.id),
            pending = true,
        )
        _state.update { it.copy(input = if (text == it.input) "" else it.input, replyTo = null, messages = it.messages + temp) }
        if (lastTypingSent != 0L) { lastTypingSent = 0L; sendTyping(false) }
        viewModelScope.launch {
            try {
                val saved = repo.send(id, body, replyTo?.id)
                _state.update { st ->
                    val without = st.messages.filterNot { it.msg.id == temp.msg.id }
                    st.copy(messages = merge(without, listOf(UiMessage(saved))))
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { st ->
                    st.copy(
                        messages = st.messages.filterNot { it.msg.id == temp.msg.id },
                        input = if (st.input.isEmpty()) body else st.input,
                        replyTo = st.replyTo ?: replyTo,
                        message = "Not sent: ${e.toUserMessage()}",
                    )
                }
            }
        }
    }

    private fun confirmEdit(m: ChatMessage, text: String) {
        val body = text.trim()
        if (body == m.body.trim()) { cancelEdit(); return }
        if (body.isEmpty() && !m.hasAttachment) return
        _state.update { s ->
            s.copy(
                editing = null, input = "",
                messages = s.messages.map { if (it.msg.id == m.id) it.copy(msg = it.msg.copy(body = body, editedAt = Instant.now().toString())) else it },
            )
        }
        act(onFail = { _state.update { s -> s.copy(messages = s.messages.map { if (it.msg.id == m.id) it.copy(msg = m) else it }) } }) {
            repo.edit(m.id, body)
        }
    }

    /** Photos, videos, documents and voice notes: upload first, then post. */
    fun sendFile(file: OutgoingFile, caption: String = "") {
        if (!canSend) return
        if (file.bytes.size > ChatRepository.MAX_FILE_BYTES) {
            _state.update { it.copy(message = "That file is too big. The limit is 25 MB.") }
            return
        }
        val replyTo = _state.value.replyTo
        val temp = UiMessage(
            ChatMessage(
                "local-" + UUID.randomUUID(), id, myId, caption.trim(), Instant.now().toString(),
                kind = file.kind, attachmentName = file.name, attachmentSize = file.bytes.size.toLong(),
                attachmentMime = file.mime, durationMs = file.durationMs, replyTo = replyTo?.id,
            ),
            pending = true,
        )
        _state.update { it.copy(replyTo = null, sendingFiles = it.sendingFiles + 1, messages = it.messages + temp) }
        viewModelScope.launch {
            try {
                val saved = repo.sendFile(id, file, caption.trim(), replyTo?.id)
                _state.update { st -> st.copy(messages = merge(st.messages.filterNot { it.msg.id == temp.msg.id }, listOf(UiMessage(saved)))) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { st ->
                    st.copy(messages = st.messages.filterNot { it.msg.id == temp.msg.id }, message = "Not sent: ${e.toUserMessage()}")
                }
            } finally {
                _state.update { it.copy(sendingFiles = (it.sendingFiles - 1).coerceAtLeast(0)) }
            }
        }
    }

    // ------------------------------------------------------------------ message actions

    fun react(m: ChatMessage, emoji: String) {
        val current = _state.value.reactions[m.id]?.get(myId)
        val remove = current == emoji
        _state.update { s ->
            val map = s.reactions[m.id].orEmpty()
            s.copy(reactions = s.reactions + (m.id to if (remove) map - myId else map + (myId to emoji)))
        }
        act(onFail = {
            _state.update { s ->
                val map = s.reactions[m.id].orEmpty()
                s.copy(reactions = s.reactions + (m.id to if (current == null) map - myId else map + (myId to current)))
            }
        }) { if (remove) repo.removeReaction(m.id) else repo.react(m.id, emoji) }
    }

    fun unsend(m: ChatMessage) {
        val before = _state.value
        removeLocally(listOf(m.id))
        act(onFail = { _state.value = before }) { repo.unsend(m.id) }
    }

    fun deleteForMe(m: ChatMessage) {
        val before = _state.value
        removeLocally(listOf(m.id))
        act(onFail = { _state.value = before }) { repo.deleteForMe(listOf(m.id)) }
    }

    fun forward(m: ChatMessage, targets: List<String>) = act {
        val n = repo.forward(m, targets)
        _state.update { it.copy(message = if (n == 1) "Forwarded" else "Forwarded to $n chats") }
    }

    fun reportMessage(messageId: String, reason: String) = act {
        feedRepo.report("message", messageId, reason)
        _state.update { it.copy(message = "Thanks. A moderator will take a look.") }
    }

    // ------------------------------------------------------------------ search

    fun openSearch(open: Boolean) = _state.update {
        if (open) it.copy(searchOpen = true) else it.copy(searchOpen = false, searchQuery = "", searchResults = emptyList(), searching = false)
    }

    fun onSearch(q: String) {
        _state.update { it.copy(searchQuery = q.take(60)) }
        searchJob?.cancel()
        if (q.trim().length < 2) { _state.update { it.copy(searchResults = emptyList(), searching = false) }; return }
        searchJob = viewModelScope.launch {
            delay(300)
            _state.update { it.copy(searching = true) }
            try {
                val r = repo.searchMessages(id, q)
                _state.update { it.copy(searchResults = r) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(message = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(searching = false) }
            }
        }
    }

    /** Scroll to a message, loading older pages until it's on screen (up to ~1,000 messages back). */
    fun jumpTo(messageId: String) {
        viewModelScope.launch {
            var tries = 0
            while (_state.value.messages.none { it.msg.id == messageId } && !_state.value.endReached && tries < 20) {
                val oldest = _state.value.messages.firstOrNull { !it.pending }?.msg ?: break
                val page = runCatching { repo.messages(id, before = oldest) }.getOrElse { break }
                _state.update { st -> st.copy(messages = merge(page.map { UiMessage(it) }, st.messages), endReached = page.size < ChatRepository.PAGE_SIZE) }
                loadExtras(page)
                tries++
            }
            if (_state.value.messages.any { it.msg.id == messageId }) {
                _state.update { it.copy(highlight = messageId, jumpTick = it.jumpTick + 1, searchOpen = false) }
                delay(2_000)
                _state.update { if (it.highlight == messageId) it.copy(highlight = null) else it }
            } else {
                _state.update { it.copy(message = "That message is too far back to show") }
            }
        }
    }

    // ------------------------------------------------------------------ read receipts

    /** Sent once the server has it; Read once everyone else in the chat has read up to it. */
    fun receipt(m: UiMessage, members: Map<String, MemberRow>): Receipt {
        if (m.pending) return Receipt.Sending
        val others = members.values.filter { it.userId != myId }
        if (others.isEmpty()) return Receipt.Sent
        val allRead = others.all { r -> (parseTimestamp(r.lastReadAt)?.toInstant() ?: Instant.EPOCH) >= m.instant }
        return if (allRead) Receipt.Read else Receipt.Sent
    }

    /** Who has read a message (for message info). */
    fun readers(m: UiMessage): List<Pair<Person, Boolean>> = _state.value.members.values
        .filter { it.userId != myId }
        .mapNotNull { r ->
            r.profile?.let { it to ((parseTimestamp(r.lastReadAt)?.toInstant() ?: Instant.EPOCH) >= m.instant) }
        }

    // ------------------------------------------------------------------ chat-level actions

    fun clearChat() = act {
        repo.clearChat(id)
        _state.update { it.copy(messages = it.messages.filter { m -> m.pending }, reactions = emptyMap(), quoted = emptyMap(), endReached = true, message = "Chat cleared") }
    }

    fun deleteChat() = act {
        repo.deleteChatForMe(id)
        _state.update { it.copy(gone = true) }
    }

    fun mute(hours: Int) = act {
        repo.setSettings(id, muteHours = hours)
        _state.update { it.copy(message = if (hours == 0) "Notifications on" else "Chat muted") }
    }

    fun reportPerson(reason: String) = act {
        val other = otherPerson ?: return@act
        feedRepo.report("profile", other.id, reason)
        _state.update { it.copy(message = "Thanks. A moderator will take a look.") }
    }

    fun toggleBlock() = act {
        val other = otherPerson ?: return@act
        if (_state.value.blocked) {
            repo.unblock(other.id)
            _state.update { it.copy(blocked = false, message = "${other.fullName.substringBefore(' ')} unblocked") }
        } else {
            repo.block(other.id)
            _state.update { it.copy(blocked = true, message = "Blocked. They can't message you, and their posts are hidden.") }
        }
    }

    fun leave() = act {
        repo.leave(id)
        _state.update { it.copy(gone = true) }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
    fun showMessage(text: String) = _state.update { it.copy(message = text) }

    fun mediaUrl(path: String, onUrl: (String) -> Unit) {
        viewModelScope.launch { runCatching { repo.mediaUrl(path) }.onSuccess(onUrl).onFailure { _state.update { s -> s.copy(message = it.toUserMessage()) } } }
    }
    suspend fun mediaUrl(path: String): String? = runCatching { repo.mediaUrl(path) }.getOrNull()

    private fun act(onFail: (Exception) -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } catch (e: Exception) {
                if (e is CancellationException) throw e
                onFail(e)
                _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    companion object {
        val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")
        fun isVisual(kind: String) = kind == MessageKind.IMAGE || kind == MessageKind.VIDEO
    }
}
