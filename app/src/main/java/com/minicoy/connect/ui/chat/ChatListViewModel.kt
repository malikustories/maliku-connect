package com.minicoy.connect.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.ChatEvent
import com.minicoy.connect.data.ChatRepository
import com.minicoy.connect.data.OfflineCache
import com.minicoy.connect.data.model.ChatMessage
import com.minicoy.connect.data.model.ConversationSummary
import com.minicoy.connect.data.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

enum class ChatFilter(val label: String) { All("All"), Unread("Unread"), Groups("Groups"), Archived("Archived") }

data class ChatListState(
    val items: List<ConversationSummary> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val filter: ChatFilter = ChatFilter.All,
    val query: String = "",
    val message: String? = null,
) {
    /** Badge count: unread chats that aren't muted or archived. */
    val totalUnread get() = items.filter { !it.muted && !it.archived }.sumOf { it.shownUnread }
    val archivedCount get() = items.count { it.archived }
    val archivedUnread get() = items.count { it.archived && it.shownUnread > 0 }

    /** What the list shows: filter, then search on names and last messages; pinned first. */
    val visible: List<ConversationSummary>
        get() {
            val q = query.trim()
            return items.asSequence()
                .filter {
                    when (filter) {
                        ChatFilter.All -> !it.archived
                        ChatFilter.Unread -> !it.archived && it.shownUnread > 0
                        ChatFilter.Groups -> !it.archived && it.isGroup
                        ChatFilter.Archived -> it.archived
                    }
                }
                .filter { q.isEmpty() || it.displayName.contains(q, true) || it.lastBody?.contains(q, true) == true }
                .sortedWith(compareByDescending<ConversationSummary> { it.pinned && filter != ChatFilter.Archived }
                    .thenByDescending { it.pinnedAt.orEmpty() }
                    .thenByDescending { it.lastAt ?: it.lastMessageAt })
                .toList()
        }
}

/** Lives as long as the signed-in tabs, so the Chats tab badge stays live everywhere. */
class ChatListViewModel(private val repo: ChatRepository, private val cache: OfflineCache) : ViewModel() {

    private val _state = MutableStateFlow(
        cache.read<List<ConversationSummary>>(CACHE_KEY).let { saved ->
            ChatListState(items = saved.orEmpty(), loading = saved == null)
        }
    )
    val state: StateFlow<ChatListState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var debounce: Job? = null

    init {
        load(spinner = false)
        viewModelScope.launch {
            repo.listEvents.collect { e ->
                when (e) {
                    is ChatRepository.ListEvent.New -> onMessage(e.message, fromMe = e.message.senderId == repo.myId)
                    ChatRepository.ListEvent.Changed -> reloadSoon()
                }
            }
        }
        viewModelScope.launch {
            repo.localEvents.collect { e ->
                when (e) {
                    is ChatEvent.Message -> onMessage(e.message, fromMe = true)
                    is ChatEvent.Read -> _state.update { s ->
                        s.copy(items = s.items.map { if (it.id == e.conversationId) it.copy(unread = 0, markedUnread = false) else it })
                    }
                    is ChatEvent.Left -> _state.update { s -> s.copy(items = s.items.filterNot { it.id == e.conversationId }) }
                    ChatEvent.Refresh -> reloadSoon()
                }
            }
        }
    }

    /** Several changes often arrive together (unsend + my settings): reload once. */
    private fun reloadSoon() {
        debounce?.cancel()
        debounce = viewModelScope.launch { delay(400); load(spinner = false) }
    }

    private fun onMessage(m: ChatMessage, fromMe: Boolean) {
        val existing = _state.value.items.firstOrNull { it.id == m.conversationId }
        if (existing == null) { reloadSoon(); return }
        val countsUnread = !fromMe && repo.openConversation.value != m.conversationId
        val updated = existing.copy(
            lastBody = m.body,
            lastKind = m.kind,
            lastSenderId = m.senderId,
            lastMessageAt = m.createdAt,
            lastAt = m.createdAt,
            unread = if (countsUnread) existing.unread + 1 else existing.unread,
        )
        _state.update { s -> s.copy(items = listOf(updated) + s.items.filterNot { it.id == m.conversationId }) }
    }

    fun refresh() = load(spinner = true)
    fun refreshQuietly() = load(spinner = false)
    fun setFilter(f: ChatFilter) = _state.update { it.copy(filter = f) }
    fun setQuery(q: String) = _state.update { it.copy(query = q.take(40)) }
    fun messageShown() = _state.update { it.copy(message = null) }

    // ------------------------------------------------------------------ per-chat actions (optimistic)

    fun pin(c: ConversationSummary) = change(c, { it.copy(pinnedAt = if (c.pinned) null else Instant.now().toString()) }) {
        repo.setSettings(c.id, pin = !c.pinned)
    }
    fun archive(c: ConversationSummary) = change(c, { it.copy(archived = !c.archived, pinnedAt = if (!c.archived) null else it.pinnedAt) }, done = if (c.archived) "Chat unarchived" else "Chat archived") {
        repo.setSettings(c.id, archive = !c.archived, pin = if (!c.archived && c.pinned) false else null)
    }
    fun mute(c: ConversationSummary, hours: Int) = change(c, { it.copy(mutedUntil = if (hours == 0) null else "infinity") }) {
        repo.setSettings(c.id, muteHours = hours)
    }
    fun toggleUnread(c: ConversationSummary) {
        if (c.shownUnread > 0) change(c, { it.copy(unread = 0, markedUnread = false) }) { repo.markRead(c.id) }
        else change(c, { it.copy(markedUnread = true) }) { repo.setSettings(c.id, unread = true) }
    }
    fun clear(c: ConversationSummary) = change(c, { it.copy(lastBody = null, lastKind = null, lastAt = null, unread = 0) }, done = "Chat cleared") {
        repo.clearChat(c.id)
    }
    fun delete(c: ConversationSummary) {
        val before = _state.value.items
        _state.update { s -> s.copy(items = s.items.filterNot { it.id == c.id }, message = "Chat deleted") }
        viewModelScope.launch {
            try { repo.deleteChatForMe(c.id) } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(items = before, message = e.toUserMessage()) }
            }
        }
    }
    fun leave(c: ConversationSummary) {
        val before = _state.value.items
        _state.update { s -> s.copy(items = s.items.filterNot { it.id == c.id }, message = "You left ${c.displayName}") }
        viewModelScope.launch {
            try { repo.leave(c.id) } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(items = before, message = e.toUserMessage()) }
            }
        }
    }

    private fun change(c: ConversationSummary, local: (ConversationSummary) -> ConversationSummary, done: String? = null, remote: suspend () -> Unit) {
        val before = _state.value.items
        _state.update { s -> s.copy(items = s.items.map { if (it.id == c.id) local(it) else it }, message = done) }
        viewModelScope.launch {
            try {
                remote()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(items = before, message = e.toUserMessage()) }
            }
        }
    }

    private companion object { const val CACHE_KEY = "chats-v2" }

    private fun load(spinner: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(refreshing = spinner, error = null) }
            try {
                val list = repo.conversations()
                _state.update { it.copy(items = list) }
                cache.write(CACHE_KEY, list)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false, refreshing = false) }
            }
        }
    }
}
