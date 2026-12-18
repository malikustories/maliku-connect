package com.minicoy.connect.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One row of the `posts_feed` view: post + author + counts. */
@Serializable
data class FeedPost(
    val id: String,
    @SerialName("author_id") val authorId: String,
    val body: String,
    @SerialName("image_url") val imageUrl: String? = null,
    val village: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("author_name") val authorName: String = "",
    @SerialName("author_avatar") val authorAvatar: String? = null,
    @SerialName("author_village") val authorVillage: String? = null,
    @SerialName("like_count") val likeCount: Long = 0,
    @SerialName("comment_count") val commentCount: Long = 0,
    @SerialName("liked_by_me") val likedByMe: Boolean = false,
    @SerialName("author_username") val authorUsername: String? = null,
    @SerialName("saved_by_me") val savedByMe: Boolean = false,
)

@Serializable
data class NewPost(
    val body: String,
    @SerialName("image_url") val imageUrl: String? = null,
    val village: String? = null,
)

/** One row of the `comments_feed` view. Replies carry [parentId]. */
@Serializable
data class Comment(
    val id: String,
    @SerialName("post_id") val postId: String,
    @SerialName("author_id") val authorId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("author_name") val authorName: String = "",
    @SerialName("author_username") val authorUsername: String? = null,
    @SerialName("author_avatar") val authorAvatar: String? = null,
    @SerialName("like_count") val likeCount: Long = 0,
    @SerialName("liked_by_me") val likedByMe: Boolean = false,
)

@Serializable
data class NewComment(
    @SerialName("post_id") val postId: String,
    val body: String,
    @SerialName("parent_id") val parentId: String? = null,
)

@Serializable
data class NewReport(
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    val reason: String,
)
