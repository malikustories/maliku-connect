package com.minicoy.connect.data

import com.minicoy.connect.data.model.ActivityItem
import com.minicoy.connect.data.model.FollowRequest
import com.minicoy.connect.data.model.PersonRow
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.model.ProfileCard
import com.minicoy.connect.data.model.Suggestion
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** A follow changed somewhere; open profiles and lists update without reloading everything. */
data class FollowChange(val userId: String, val status: String?)

/**
 * Accounts, public profiles, follows, people search and activity.
 * Every rule (privacy, blocks, username limits) is checked again on the server.
 */
class ProfileRepository(private val supabase: SupabaseClient) {

    private val db get() = supabase.postgrest
    private val _follows = MutableSharedFlow<FollowChange>(extraBufferCapacity = 16)
    val followChanges: SharedFlow<FollowChange> = _follows.asSharedFlow()

    // ------------------------------------------------------------------ my account

    /** My full row, including role and privacy settings that others can't read. */
    suspend fun getProfile(userId: String): Profile? =
        db.rpc("my_profile").decodeList<Profile>().firstOrNull { it.id == userId }

    suspend fun updateProfile(
        userId: String,
        fullName: String,
        username: String,
        village: String,
        bio: String?,
        avatarUrl: String?,
        coverUrl: String?,
        birthdate: String? = null,
        showBirthday: Boolean? = null,
    ): Profile {
        db.from("profiles").update(
            buildJsonObject {
                if (birthdate != null) put("birthdate", birthdate)
                if (showBirthday != null) put("show_birthday", showBirthday)
                put("full_name", fullName.trim())
                put("username", username.trim().trimStart('@').lowercase())
                put("village", village)
                put("bio", bio?.trim()?.ifBlank { null })
                put("avatar_url", avatarUrl)
                put("cover_url", coverUrl)
            }
        ) { filter { eq("id", userId) } }
        return getProfile(userId) ?: error("Profile not found")
    }

    suspend fun updatePrivacy(userId: String, isPrivate: Boolean, showLastSeen: Boolean, allowMessages: String, showBirthday: Boolean? = null): Profile {
        db.from("profiles").update(
            buildJsonObject {
                if (showBirthday != null) put("show_birthday", showBirthday)
                put("is_private", isPrivate)
                put("show_last_seen", showLastSeen)
                put("allow_messages", allowMessages)
            }
        ) { filter { eq("id", userId) } }
        return getProfile(userId) ?: error("Profile not found")
    }

    // ------------------------------------------------------------------ birthdays

    suspend fun birthdaysToday(): List<com.minicoy.connect.data.model.BirthdayPerson> = db.rpc("birthdays_today").decodeList()

    suspend fun wishBirthday(userId: String) {
        db.from("birthday_wishes").insert(buildJsonObject { put("to_id", userId) })
    }

    suspend fun myBirthdayWishes(): List<com.minicoy.connect.data.model.BirthdayWish> = db.rpc("my_birthday_wishes").decodeList()

    /** Null when the username can be used, otherwise the reason it can't. */
    suspend fun usernameProblem(name: String): String? {
        val r = db.rpc("username_available", buildJsonObject { put("name", name) }).data.trim()
        return if (r == "null" || r.isEmpty()) null else runCatching {
            kotlinx.serialization.json.Json.parseToJsonElement(r).jsonPrimitive.content
        }.getOrDefault(r.trim('"'))
    }

    /** Uploads a compressed JPEG to avatars/<user id>/... and returns its public URL. */
    suspend fun uploadAvatar(userId: String, jpeg: ByteArray): String = upload(userId, "avatar", jpeg)

    suspend fun uploadCover(userId: String, jpeg: ByteArray): String = upload(userId, "cover", jpeg)

    private suspend fun upload(userId: String, kind: String, jpeg: ByteArray): String {
        val path = "$userId/$kind-${System.currentTimeMillis()}.jpg"
        val bucket = supabase.storage.from("avatars")
        bucket.upload(path, jpeg) { contentType = ContentType.Image.JPEG }
        return bucket.publicUrl(path)
    }

    suspend fun deleteAccount(confirmUsername: String) {
        db.rpc("delete_my_account", buildJsonObject { put("confirm", confirmUsername) })
    }

    // ------------------------------------------------------------------ other people

    suspend fun card(userId: String): ProfileCard? =
        db.rpc("profile_card", buildJsonObject { put("target", userId) }).decodeList<ProfileCard>().firstOrNull()

    suspend fun idForUsername(handle: String): String? {
        val r = db.rpc("profile_by_username", buildJsonObject { put("handle", handle) }).data.trim()
        return if (r == "null" || r.isEmpty()) null else r.trim('"')
    }

    suspend fun search(query: String, max: Int = 30): List<PersonRow> =
        if (query.isBlank()) emptyList()
        else db.rpc("search_people", buildJsonObject { put("q", query.trim()); put("max_items", max) }).decodeList()

    suspend fun suggestions(max: Int = 12): List<Suggestion> =
        db.rpc("suggest_people", buildJsonObject { put("max_items", max) }).decodeList()

    suspend fun followers(userId: String): List<PersonRow> = followList(userId, "followers")
    suspend fun following(userId: String): List<PersonRow> = followList(userId, "following")

    private suspend fun followList(userId: String, which: String): List<PersonRow> =
        db.rpc("follow_list", buildJsonObject { put("target", userId); put("which", which) }).decodeList()

    /** Returns "accepted", or "pending" for a private account. */
    suspend fun follow(userId: String): String {
        val r = db.rpc("follow_user", buildJsonObject { put("target", userId) }).data.trim().trim('"')
        _follows.tryEmit(FollowChange(userId, r))
        return r
    }

    suspend fun unfollow(userId: String) {
        db.rpc("unfollow_user", buildJsonObject { put("target", userId) })
        _follows.tryEmit(FollowChange(userId, null))
    }

    suspend fun followRequests(): List<FollowRequest> = db.rpc("follow_requests").decodeList()

    suspend fun respond(followerId: String, accept: Boolean) {
        db.rpc("respond_follow", buildJsonObject { put("follower", followerId); put("accept", accept) })
    }

    suspend fun removeFollower(followerId: String) {
        db.rpc("remove_follower", buildJsonObject { put("follower", followerId) })
    }

    suspend fun activity(): List<ActivityItem> = db.rpc("my_activity", buildJsonObject { put("max_items", 100) }).decodeList()

}
