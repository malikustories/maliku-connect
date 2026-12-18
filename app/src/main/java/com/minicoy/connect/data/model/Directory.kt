package com.minicoy.connect.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DirectoryEntry(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    val name: String,
    val category: String,
    val village: String? = null,
    val phone: String? = null,
    val whatsapp: String? = null,
    val description: String? = null,
    val verified: Boolean = false,
    @SerialName("created_at") val createdAt: String,
    val owner: CommentAuthor? = null,
)

/** Body for insert and update. Fields have no defaults so nulls are sent and clear old values. */
@Serializable
data class DirectoryInput(
    val name: String,
    val category: String,
    val village: String?,
    val phone: String?,
    val whatsapp: String?,
    val description: String?,
)
