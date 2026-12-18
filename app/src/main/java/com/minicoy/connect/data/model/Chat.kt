package com.minicoy.connect.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/** One row of the chat list, from the my_conversations() function. */
@Serializable
data class ConversationSummary(
    val id: String,
    @SerialName("is_group") val isGroup: Boolean = false,
    val title: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String,
    @SerialName("other_user_id") val otherUserId: String? = null,
    @SerialName("other_name") val otherName: String? = null,
    @SerialName("other_avatar") val otherAvatar: String? = null,
    @SerialName("other_last_seen") val otherLastSeen: String? = null,
    @SerialName("last_body") val lastBody: String? = null,
    @SerialName("last_sender_id") val lastSenderId: String? = null,
    @SerialName("last_kind") val lastKind: String? = null,
    @SerialName("last_at") val lastAt: String? = null,
    val unread: Int = 0,
    @SerialName("member_count") val memberCount: Int = 0,
    val archived: Boolean = false,
    @SerialName("pinned_at") val pinnedAt: String? = null,
    @SerialName("muted_until") val mutedUntil: String? = null,
    @SerialName("marked_unread") val markedUnread: Boolean = false,
    @SerialName("my_role") val myRole: String = "member",
) {
    val displayName: String
        get() = if (isGroup) title?.ifBlank { null } ?: "Group" else otherName?.ifBlank { null } ?: "Islander"
    val pinned get() = pinnedAt != null
    val muted: Boolean
        get() {
            val until = mutedUntil ?: return false
            return until.startsWith("infinity") ||
                runCatching { Instant.parse(normalizeTs(until)).isAfter(Instant.now()) }.getOrDefault(false)
        }
    /** Unread count as shown: a chat marked unread shows at least one. */
    val shownUnread get() = if (markedUnread && unread == 0) 1 else unread
}

/** Postgres timestamps come back as "2026-12-17T10:00:00.123+00:00"; Instant.parse wants an offset it understands. */
internal fun normalizeTs(s: String): String = s.replace(' ', 'T').let { if (it.endsWith("+00")) "$it:00" else it }

object MessageKind {
    const val TEXT = "text"
    const val IMAGE = "image"
    const val VIDEO = "video"
    const val FILE = "file"
    const val VOICE = "voice"
}

const val MESSAGE_COLUMNS =
    "id, conversation_id, sender_id, body, created_at, kind, attachment_path, attachment_name, attachment_size, " +
        "attachment_mime, duration_ms, reply_to, forwarded, edited_at"

@Serializable
data class ChatMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String = "",
    @SerialName("created_at") val createdAt: String,
    val kind: String = MessageKind.TEXT,
    @SerialName("attachment_path") val attachmentPath: String? = null,
    @SerialName("attachment_name") val attachmentName: String? = null,
    @SerialName("attachment_size") val attachmentSize: Long? = null,
    @SerialName("attachment_mime") val attachmentMime: String? = null,
    @SerialName("duration_ms") val durationMs: Int? = null,
    @SerialName("reply_to") val replyTo: String? = null,
    val forwarded: Boolean = false,
    @SerialName("edited_at") val editedAt: String? = null,
) {
    val hasAttachment get() = attachmentPath != null
    /** One-line preview for lists, replies and notifications. */
    fun preview(): String = previewOf(kind, body, durationMs)
}

fun previewOf(kind: String?, body: String?, durationMs: Int? = null): String {
    val caption = body?.trim().orEmpty()
    fun withCaption(label: String) = if (caption.isEmpty()) label else "$label · $caption"
    return when (kind) {
        MessageKind.IMAGE -> withCaption("Photo")
        MessageKind.VIDEO -> withCaption("Video")
        MessageKind.FILE -> withCaption("Document")
        MessageKind.VOICE -> "Voice message" + (durationMs?.let { " " + formatDuration(it) } ?: "")
        else -> caption
    }
}

fun formatDuration(ms: Int): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

@Serializable
data class NewMessage(
    @SerialName("conversation_id") val conversationId: String,
    val body: String,
    val kind: String = MessageKind.TEXT,
    @SerialName("attachment_path") val attachmentPath: String? = null,
    @SerialName("attachment_name") val attachmentName: String? = null,
    @SerialName("attachment_size") val attachmentSize: Long? = null,
    @SerialName("attachment_mime") val attachmentMime: String? = null,
    @SerialName("duration_ms") val durationMs: Int? = null,
    @SerialName("reply_to") val replyTo: String? = null,
    val forwarded: Boolean = false,
)

@Serializable
data class Reaction(
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
    val emoji: String,
)

/** A person as shown in pickers and member lists. */
@Serializable
data class Person(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val village: String? = null,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
)

@Serializable
data class ConversationInfo(
    val id: String,
    @SerialName("is_group") val isGroup: Boolean = false,
    val title: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    val description: String? = null,
    @SerialName("only_admins_send") val onlyAdminsSend: Boolean = false,
    @SerialName("only_admins_edit") val onlyAdminsEdit: Boolean = false,
)

/** Someone in a chat, with their role and how far they've read. */
@Serializable
data class MemberRow(
    @SerialName("user_id") val userId: String,
    val role: String = "member",
    @SerialName("last_read_at") val lastReadAt: String? = null,
    val profile: Person? = null,
)

/** My private settings for one chat (only ever visible to me). */
@Serializable
data class ChatSettings(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("cleared_at") val clearedAt: String? = null,
    val hidden: Boolean = false,
    val archived: Boolean = false,
    @SerialName("pinned_at") val pinnedAt: String? = null,
    @SerialName("muted_until") val mutedUntil: String? = null,
    @SerialName("marked_unread") val markedUnread: Boolean = false,
)
