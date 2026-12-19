package com.minicoy.connect.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** My own account row (from the `my_profile` RPC). Others' profiles come as [ProfileCard]. */
@Serializable
data class Profile(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    val village: String? = null,
    val bio: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    val role: String = "member",
    val suspended: Boolean = false,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("show_last_seen") val showLastSeen: Boolean = true,
    @SerialName("allow_messages") val allowMessages: String = "everyone",
    @SerialName("username_changed_at") val usernameChangedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    /** Only ever in my own row (my_profile); never readable for other members. */
    val birthdate: String? = null,
    @SerialName("show_birthday") val showBirthday: Boolean = false,
) {
    /** Ready once it has a name, a village, a username and a date of birth (18+). */
    val isComplete: Boolean get() = fullName.isNotBlank() && !village.isNullOrBlank() && !username.isNullOrBlank() && !birthdate.isNullOrBlank()

    val firstName: String get() = fullName.trim().substringBefore(' ')
    val handle: String get() = username?.let { "@$it" } ?: ""

    val isStaff: Boolean get() = role == "moderator" || role == "admin"
    val isAdmin: Boolean get() = role == "admin"
}

/** Someone's public profile, as the `profile_card` RPC shows it to me. */
@Serializable
data class ProfileCard(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    val village: String? = null,
    val bio: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("allow_messages") val allowMessages: String = "everyone",
    @SerialName("posts_count") val postsCount: Long = 0,
    @SerialName("followers_count") val followersCount: Long = 0,
    @SerialName("following_count") val followingCount: Long = 0,
    /** My follow of them: null, "pending" or "accepted". */
    @SerialName("my_status") val myStatus: String? = null,
    @SerialName("follows_me") val followsMe: Boolean = false,
    @SerialName("can_view") val canView: Boolean = true,
    @SerialName("i_blocked") val iBlocked: Boolean = false,
) {
    val following get() = myStatus == "accepted"
    val requested get() = myStatus == "pending"
}

/** A person in a list: search results, followers, following, likers. */
@Serializable
data class PersonRow(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val village: String? = null,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("my_status") val myStatus: String? = null,
)

/** Someone the home screen suggests following, with a short reason ("Follows you", "2 mutuals"). */
@Serializable
data class Suggestion(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val village: String? = null,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("follows_me") val followsMe: Boolean = false,
    val mutuals: Long = 0,
    val reason: String = "",
    /** Set in the app after tapping Follow. */
    val myStatus: String? = null,
)

@Serializable
data class FollowRequest(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val village: String? = null,
    @SerialName("requested_at") val requestedAt: String? = null,
)

/** One line in Activity: someone liked, commented, replied or followed. */
@Serializable
data class ActivityItem(
    val kind: String,
    @SerialName("actor_id") val actorId: String,
    @SerialName("actor_name") val actorName: String = "",
    @SerialName("actor_username") val actorUsername: String? = null,
    @SerialName("actor_avatar") val actorAvatar: String? = null,
    @SerialName("post_id") val postId: String? = null,
    @SerialName("comment_id") val commentId: String? = null,
    val snippet: String? = null,
    @SerialName("post_image") val postImage: String? = null,
    @SerialName("created_at") val createdAt: String,
)

/** Shown as "@handle" when there is one, otherwise the name. */
fun handleOrName(username: String?, name: String?): String =
    username?.let { "@$it" } ?: name?.ifBlank { null } ?: "Islander"


/** Someone whose public birthday is today (and me, if it's mine). */
@Serializable
data class BirthdayPerson(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val village: String? = null,
    @SerialName("is_me") val isMe: Boolean = false,
    @SerialName("wished_by_me") val wishedByMe: Boolean = false,
    val wishes: Int = 0,
)

@Serializable
data class BirthdayWish(
    @SerialName("from_id") val fromId: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)
