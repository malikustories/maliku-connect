package com.minicoy.connect.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Announcement(
    val id: String,
    @SerialName("author_id") val authorId: String,
    val category: String,
    val title: String,
    val body: String,
    @SerialName("event_at") val eventAt: String? = null,
    val pinned: Boolean = false,
    @SerialName("created_at") val createdAt: String,
    val author: CommentAuthor? = null,
    /** Posted by island staff (set by the server, not the app). */
    val official: Boolean = false,
)

/** Name, handle and photo of whoever wrote something. */
@Serializable
data class CommentAuthor(
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

/** Body for insert and update. `event_at` is sent as null to clear it. */
@Serializable
data class AnnouncementInput(
    val category: String,
    val title: String,
    val body: String,
    @SerialName("event_at") val eventAt: String?,
    val pinned: Boolean,
)
