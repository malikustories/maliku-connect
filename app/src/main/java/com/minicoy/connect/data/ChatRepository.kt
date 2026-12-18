package com.minicoy.connect.data

import com.minicoy.connect.data.model.ChatMessage
import com.minicoy.connect.data.model.ConversationInfo
import com.minicoy.connect.data.model.ConversationSummary
import com.minicoy.connect.data.model.MESSAGE_COLUMNS
import com.minicoy.connect.data.model.MemberRow
import com.minicoy.connect.data.model.MessageKind
import com.minicoy.connect.data.model.NewMessage
import com.minicoy.connect.data.model.Person
import com.minicoy.connect.data.model.Reaction
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeOldRecordOrNull
import io.github.jan.supabase.realtime.decodeRecordOrNull
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID
import kotlin.time.Duration.Companion.hours

/** Something changed in my chats that the list and badge should reflect. */
sealed interface ChatEvent {
    data class Message(val message: ChatMessage) : ChatEvent
    data class Read(val conversationId: String) : ChatEvent
    data class Left(val conversationId: String) : ChatEvent
    data object Refresh : ChatEvent
}

/** Live changes inside one open chat. */
sealed interface ConversationEvent {
    data class Inserted(val message: ChatMessage) : ConversationEvent
    data class Updated(val message: ChatMessage) : ConversationEvent
    data class Deleted(val messageId: String) : ConversationEvent
    data class ReactionSet(val reaction: Reaction) : ConversationEvent
    data class ReactionRemoved(val messageId: String, val userId: String) : ConversationEvent
    /** Members, roles, read receipts or group details changed: reload them. */
    data object MembersChanged : ConversationEvent
    data object InfoChanged : ConversationEvent
}

@Serializable
data class TypingSignal(
    @SerialName("user_id") val userId: String,
    val name: String = "",
    val typing: Boolean = true,
)

/** A file picked or recorded on the phone, ready to upload. */
class OutgoingFile(
    val bytes: ByteArray,
    val kind: String,
    val mime: String,
    val name: String?,
    val extension: String,
    val durationMs: Int? = null,
)

class ChatRepository(private val supabase: SupabaseClient) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db get() = supabase.postgrest
    private val media get() = supabase.storage.from(MEDIA_BUCKET)
    val myId: String get() = supabase.auth.currentUserOrNull()?.id ?: error("Not signed in")

    /** The chat currently on screen, so its new messages don't count as unread. */
    val openConversation = MutableStateFlow<String?>(null)

    private val local = MutableSharedFlow<ChatEvent>(extraBufferCapacity = 32)
    val localEvents: SharedFlow<ChatEvent> = local.asSharedFlow()

    // ------------------------------------------------------------------ realtime

    /**
     * Everything the chat list needs, live: new messages in any of my chats, plus a nudge to reload
     * when a message is edited or unsent, my settings change (also from my other phone) or a group
     * changes. Realtime applies the same row-level security as the database, so this only carries
     * my chats. Shared: the chat list and the tab badge use one connection.
     */
    val listEvents: SharedFlow<ListEvent> = channelFlow {
        val ch = supabase.channel("chat-list-${UUID.randomUUID()}")
        val inserts = ch.postgresChangeFlow<PostgresAction.Insert>(schema = "public") { table = "messages" }
        val updates = ch.postgresChangeFlow<PostgresAction.Update>(schema = "public") { table = "messages" }
        val deletes = ch.postgresChangeFlow<PostgresAction.Delete>(schema = "public") { table = "messages" }
        val settings = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "chat_settings" }
        val groups = ch.postgresChangeFlow<PostgresAction.Update>(schema = "public") { table = "conversations" }
        launch { inserts.collect { a -> a.decodeRecordOrNull<ChatMessage>()?.let { send(ListEvent.New(it)) } } }
        launch { updates.collect { send(ListEvent.Changed) } }
        launch { deletes.collect { send(ListEvent.Changed) } }
        launch { settings.collect { send(ListEvent.Changed) } }
        launch { groups.collect { send(ListEvent.Changed) } }
        subscribeUntilCancelled(ch)
    }.shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 0)

    sealed interface ListEvent {
        data class New(val message: ChatMessage) : ListEvent
        data object Changed : ListEvent
    }

    /** Live messages, edits, unsends, reactions and member changes for one open chat. */
    fun conversationEvents(conversationId: String): Flow<ConversationEvent> = channelFlow {
        val ch = supabase.channel("conv-$conversationId-${UUID.randomUUID()}")
        val inserts = ch.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "messages"; filter("conversation_id", FilterOperator.EQ, conversationId)
        }
        val updates = ch.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
            table = "messages"; filter("conversation_id", FilterOperator.EQ, conversationId)
        }
        // Deletes carry only the id (and can't be filtered), so the screen checks whether it has it.
        val deletes = ch.postgresChangeFlow<PostgresAction.Delete>(schema = "public") { table = "messages" }
        val reactions = ch.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "message_reactions"; filter("conversation_id", FilterOperator.EQ, conversationId)
        }
        val reactionDeletes = ch.postgresChangeFlow<PostgresAction.Delete>(schema = "public") { table = "message_reactions" }
        val members = ch.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "conversation_members"; filter("conversation_id", FilterOperator.EQ, conversationId)
        }
        val info = ch.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
            table = "conversations"; filter("id", FilterOperator.EQ, conversationId)
        }
        launch { inserts.collect { a -> a.decodeRecordOrNull<ChatMessage>()?.let { send(ConversationEvent.Inserted(it)) } } }
        launch { updates.collect { a -> a.decodeRecordOrNull<ChatMessage>()?.let { send(ConversationEvent.Updated(it)) } } }
        launch { deletes.collect { a -> a.oldRecord["id"]?.jsonPrimitive?.content?.let { send(ConversationEvent.Deleted(it)) } } }
        launch {
            reactions.collect { a ->
                when (a) {
                    is PostgresAction.Insert -> a.decodeRecordOrNull<Reaction>()?.let { send(ConversationEvent.ReactionSet(it)) }
                    is PostgresAction.Update -> a.decodeRecordOrNull<Reaction>()?.let { send(ConversationEvent.ReactionSet(it)) }
                    else -> Unit
                }
            }
        }
        launch {
            reactionDeletes.collect { a ->
                a.decodeOldRecordOrNull<ReactionKey>()?.let { send(ConversationEvent.ReactionRemoved(it.messageId, it.userId)) }
            }
        }
        launch { members.collect { send(ConversationEvent.MembersChanged) } }
        launch { info.collect { send(ConversationEvent.InfoChanged) } }
        subscribeUntilCancelled(ch)
    }

    @Serializable
    private data class ReactionKey(@SerialName("message_id") val messageId: String, @SerialName("user_id") val userId: String)

    /** Typing indicators for one chat, over a private channel only its members can join. */
    inner class TypingLink(conversationId: String) {
        private val rt: RealtimeChannel = supabase.channel("chat:$conversationId") {
            isPrivate = true
            broadcast { receiveOwnBroadcasts = false }
        }
        private var joined = false
        private val joinLock = Mutex()

        fun signals(): Flow<TypingSignal> = channelFlow {
            launch { rt.broadcastFlow<TypingSignal>("typing").collect { send(it) } }
            joinLock.withLock { if (!joined) { rt.subscribe(); joined = true } }
            try { awaitCancellation() } finally {
                withContext(NonCancellable) { runCatching { supabase.realtime.removeChannel(rt) } }
            }
        }

        suspend fun send(signal: TypingSignal) {
            if (joined) runCatching { rt.broadcast("typing", signal) }
        }
    }

    private suspend fun subscribeUntilCancelled(ch: RealtimeChannel) {
        try {
            ch.subscribe()
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { runCatching { supabase.realtime.removeChannel(ch) } }
        }
    }

    // ------------------------------------------------------------------ reading

    suspend fun conversations(): List<ConversationSummary> =
        db.rpc("my_conversations").decodeList()

    suspend fun conversation(id: String): ConversationInfo? =
        db.from("conversations").select(
            Columns.raw("id, is_group, title, created_by, description, only_admins_send, only_admins_edit")
        ) { filter { eq("id", id) } }.decodeSingleOrNull()

    suspend fun memberRows(id: String): List<MemberRow> =
        db.from("conversation_members").select(
            Columns.raw("user_id, role, last_read_at, profile:profiles!conversation_members_user_id_fkey(id, full_name, username, avatar_url, village, last_seen_at)")
        ) { filter { eq("conversation_id", id) } }
            .decodeList<MemberRow>()
            .sortedBy { it.profile?.fullName?.lowercase() ?: "" }

    suspend fun members(id: String): List<Person> = memberRows(id).mapNotNull { it.profile }

    /** Newest first; pass the oldest loaded message to page back (ties on time are broken by id). */
    suspend fun messages(conversationId: String, before: ChatMessage? = null, limit: Int = PAGE_SIZE): List<ChatMessage> =
        db.from("messages").select(Columns.raw(MESSAGE_COLUMNS)) {
            filter {
                eq("conversation_id", conversationId)
                if (before != null) or {
                    lt("created_at", before.createdAt)
                    and { eq("created_at", before.createdAt); lt("id", before.id) }
                }
            }
            order("created_at", Order.DESCENDING)
            order("id", Order.DESCENDING)
            limit(limit.toLong())
        }.decodeList()

    /** Specific messages (e.g. the originals that replies quote). Ones I can't see simply don't come back. */
    suspend fun messagesById(ids: Collection<String>): List<ChatMessage> =
        if (ids.isEmpty()) emptyList() else db.from("messages").select(Columns.raw(MESSAGE_COLUMNS)) {
            filter { isIn("id", ids.toList()) }
        }.decodeList()

    suspend fun reactionsFor(messageIds: Collection<String>): List<Reaction> =
        if (messageIds.isEmpty()) emptyList() else db.from("message_reactions").select(Columns.raw("message_id, user_id, emoji")) {
            filter { isIn("message_id", messageIds.toList()) }
        }.decodeList()

    suspend fun searchMessages(conversationId: String, query: String): List<ChatMessage> {
        val q = query.trim().replace("%", "").replace("_", "").take(60)
        if (q.length < 2) return emptyList()
        return db.from("messages").select(Columns.raw(MESSAGE_COLUMNS)) {
            filter { eq("conversation_id", conversationId); ilike("body", "%$q%") }
            order("created_at", Order.DESCENDING)
            limit(50)
        }.decodeList()
    }

    // ------------------------------------------------------------------ sending

    suspend fun send(conversationId: String, body: String, replyTo: String? = null): ChatMessage =
        insert(NewMessage(conversationId, body, replyTo = replyTo))

    /** Uploads the file into the chat's private folder, then posts the message. A failed post removes the upload. */
    suspend fun sendFile(conversationId: String, file: OutgoingFile, caption: String, replyTo: String?): ChatMessage {
        val path = "$conversationId/$myId/${UUID.randomUUID()}.${file.extension}"
        media.upload(path, file.bytes) {
            upsert = false
            contentType = runCatching { ContentType.parse(file.mime) }.getOrNull()
        }
        return try {
            insert(
                NewMessage(
                    conversationId = conversationId,
                    body = caption,
                    kind = file.kind,
                    attachmentPath = path,
                    attachmentName = file.name?.take(200),
                    attachmentSize = file.bytes.size.toLong(),
                    attachmentMime = file.mime,
                    durationMs = file.durationMs,
                    replyTo = replyTo,
                )
            )
        } catch (e: Exception) {
            withContext(NonCancellable) { runCatching { media.delete(path) } }
            throw e
        }
    }

    /** Forward a copy to other chats. Files are copied into each chat's own folder. */
    suspend fun forward(message: ChatMessage, targets: List<String>): Int {
        var sent = 0
        for (target in targets) {
            val src = message.attachmentPath
            if (src == null) {
                insert(NewMessage(target, message.body, forwarded = true))
            } else {
                val ext = src.substringAfterLast('.', "bin")
                val copy = "$target/$myId/${UUID.randomUUID()}.$ext"
                media.copy(src, copy)
                try {
                    insert(
                        NewMessage(
                            conversationId = target, body = message.body, kind = message.kind,
                            attachmentPath = copy, attachmentName = message.attachmentName,
                            attachmentSize = message.attachmentSize, attachmentMime = message.attachmentMime,
                            durationMs = message.durationMs, forwarded = true,
                        )
                    )
                } catch (e: Exception) {
                    withContext(NonCancellable) { runCatching { media.delete(copy) } }
                    throw e
                }
            }
            sent++
        }
        return sent
    }

    private suspend fun insert(m: NewMessage): ChatMessage {
        val msg = db.from("messages").insert(m) { select(Columns.raw(MESSAGE_COLUMNS)) }.decodeSingle<ChatMessage>()
        local.tryEmit(ChatEvent.Message(msg))
        return msg
    }

    // ------------------------------------------------------------------ media access

    private val signed = HashMap<String, Pair<String, Long>>()
    private val signLock = Mutex()

    /** Short-lived link to a private chat file (cached until shortly before it expires). */
    suspend fun mediaUrl(path: String): String = signLock.withLock {
        val now = System.currentTimeMillis()
        signed[path]?.takeIf { it.second > now + 5 * 60_000 }?.let { return it.first }
        val url = media.createSignedUrl(path, 1.hours)
        signed[path] = url to now + 60 * 60_000
        url
    }

    suspend fun downloadMedia(path: String): ByteArray = media.downloadAuthenticated(path)

    // ------------------------------------------------------------------ changing messages

    suspend fun edit(messageId: String, body: String) {
        db.rpc("edit_message", buildJsonObject { put("msg", messageId); put("new_body", body) })
        local.tryEmit(ChatEvent.Refresh)
    }

    /** Unsend for everyone: the message row is deleted; the server queues its file for removal. */
    suspend fun unsend(messageId: String) {
        db.from("messages").delete { filter { eq("id", messageId) } }
        local.tryEmit(ChatEvent.Refresh)
    }

    suspend fun deleteForMe(messageIds: List<String>) {
        db.rpc("delete_messages_for_me", buildJsonObject { put("msg_ids", JsonArray(messageIds.map { JsonPrimitive(it) })) })
        local.tryEmit(ChatEvent.Refresh)
    }

    suspend fun react(messageId: String, emoji: String) {
        db.from("message_reactions").upsert(
            buildJsonObject { put("message_id", messageId); put("user_id", myId); put("emoji", emoji) }
        ) { onConflict = "message_id,user_id" }
    }

    suspend fun removeReaction(messageId: String) {
        db.from("message_reactions").delete { filter { eq("message_id", messageId); eq("user_id", myId) } }
    }

    // ------------------------------------------------------------------ chat-level actions

    suspend fun markRead(conversationId: String) {
        db.rpc("mark_conversation_read", buildJsonObject { put("conv", conversationId) })
        local.tryEmit(ChatEvent.Read(conversationId))
    }

    suspend fun clearChat(conversationId: String) {
        db.rpc("clear_chat", buildJsonObject { put("conv", conversationId) })
        local.tryEmit(ChatEvent.Refresh)
    }

    suspend fun deleteChatForMe(conversationId: String) {
        db.rpc("delete_chat_for_me", buildJsonObject { put("conv", conversationId) })
        local.tryEmit(ChatEvent.Left(conversationId))
    }

    /** Personal settings; null leaves a setting unchanged. muteHours: 0 unmute, -1 always. */
    suspend fun setSettings(
        conversationId: String,
        archive: Boolean? = null,
        pin: Boolean? = null,
        muteHours: Int? = null,
        unread: Boolean? = null,
    ) {
        db.rpc("set_chat_settings", buildJsonObject {
            put("conv", conversationId)
            put("archive", archive?.let { JsonPrimitive(it) } ?: JsonNull)
            put("pin", pin?.let { JsonPrimitive(it) } ?: JsonNull)
            put("mute_hours", muteHours?.let { JsonPrimitive(it) } ?: JsonNull)
            put("unread", unread?.let { JsonPrimitive(it) } ?: JsonNull)
        })
        local.tryEmit(ChatEvent.Refresh)
    }

    suspend fun startDirect(otherUserId: String): String =
        db.rpc("start_direct_chat", buildJsonObject { put("other_user", otherUserId) }).decodeAs<String>()

    suspend fun createGroup(title: String, memberIds: List<String>): String {
        val id = db.rpc("create_group_chat", buildJsonObject {
            put("group_title", title)
            put("member_ids", JsonArray(memberIds.map { JsonPrimitive(it) }))
        }).decodeAs<String>()
        local.tryEmit(ChatEvent.Refresh)
        return id
    }

    suspend fun addMembers(conversationId: String, memberIds: List<String>) {
        db.rpc("add_group_members", buildJsonObject {
            put("conv", conversationId)
            put("member_ids", JsonArray(memberIds.map { JsonPrimitive(it) }))
        })
        local.tryEmit(ChatEvent.Refresh)
    }

    suspend fun updateGroup(
        conversationId: String,
        title: String? = null,
        description: String? = null,
        onlyAdminsSend: Boolean? = null,
        onlyAdminsEdit: Boolean? = null,
    ) {
        db.rpc("update_group", buildJsonObject {
            put("conv", conversationId)
            put("new_title", title?.let { JsonPrimitive(it) } ?: JsonNull)
            put("new_description", description?.let { JsonPrimitive(it) } ?: JsonNull)
            put("admins_only_send", onlyAdminsSend?.let { JsonPrimitive(it) } ?: JsonNull)
            put("admins_only_edit", onlyAdminsEdit?.let { JsonPrimitive(it) } ?: JsonNull)
        })
        local.tryEmit(ChatEvent.Refresh)
    }

    suspend fun setMemberRole(conversationId: String, userId: String, admin: Boolean) {
        db.rpc("set_member_role", buildJsonObject {
            put("conv", conversationId); put("member", userId); put("new_role", if (admin) "admin" else "member")
        })
    }

    suspend fun removeMember(conversationId: String, userId: String) {
        db.rpc("remove_group_member", buildJsonObject { put("conv", conversationId); put("member", userId) })
    }

    suspend fun leave(conversationId: String) {
        db.rpc("leave_chat", buildJsonObject { put("conv", conversationId) })
        local.tryEmit(ChatEvent.Left(conversationId))
    }

    suspend fun touchLastSeen() {
        runCatching { db.rpc("touch_last_seen") }
    }

    // ------------------------------------------------------------------ people

    /** People search for starting chats, by name or @username. Empty query: people from the given village. */
    suspend fun searchPeople(query: String, village: String?): List<Person> {
        if (query.isNotBlank()) {
            return db.rpc("search_people", buildJsonObject { put("q", query.trim()); put("max_items", 40) })
                .decodeList<com.minicoy.connect.data.model.PersonRow>()
                .map { Person(it.id, it.fullName, it.username, it.avatarUrl, it.village) }
        }
        val blocked = blockedIds()
        return db.from("profiles").select(Columns.raw("id, full_name, username, avatar_url, village")) {
            filter {
                neq("id", myId)
                neq("full_name", "")
                if (village != null) eq("village", village)
            }
            order("full_name", Order.ASCENDING)
            limit(40)
        }.decodeList<Person>().filterNot { it.id in blocked }
    }

    suspend fun person(id: String): Person? =
        db.from("profiles").select(Columns.raw("id, full_name, username, avatar_url, village, last_seen_at")) {
            filter { eq("id", id) }
        }.decodeSingleOrNull()

    suspend fun blockedIds(): Set<String> =
        db.from("blocks").select(Columns.raw("blocked_id")) { filter { eq("blocker_id", myId) } }
            .decodeList<BlockRow>().map { it.blockedId }.toSet()

    suspend fun block(userId: String) {
        db.from("blocks").insert(buildJsonObject { put("blocked_id", userId) })
        local.tryEmit(ChatEvent.Refresh)
    }

    suspend fun unblock(userId: String) {
        db.from("blocks").delete { filter { eq("blocker_id", myId); eq("blocked_id", userId) } }
        local.tryEmit(ChatEvent.Refresh)
    }

    @Serializable
    private data class BlockRow(@SerialName("blocked_id") val blockedId: String)

    companion object {
        const val PAGE_SIZE = 50
        const val MEDIA_BUCKET = "chat-media"
        const val MAX_FILE_BYTES = 25L * 1024 * 1024
        val EDIT_WINDOW_MS = 24L * 60 * 60 * 1000
        fun isMedia(kind: String) = kind == MessageKind.IMAGE || kind == MessageKind.VIDEO
    }
}
