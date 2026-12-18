package com.minicoy.connect.data

import com.minicoy.connect.data.model.Comment
import com.minicoy.connect.data.model.FeedPost
import com.minicoy.connect.data.model.NewComment
import com.minicoy.connect.data.model.NewPost
import com.minicoy.connect.data.model.NewReport
import com.minicoy.connect.data.model.PersonRow
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

/** Changes made on one screen that other screens (the feed list) should reflect at once. */
sealed interface FeedChange {
    data class Created(val post: FeedPost) : FeedChange
    data class Updated(val post: FeedPost) : FeedChange
    data class Deleted(val postId: String) : FeedChange
    data class AuthorBlocked(val userId: String) : FeedChange
}

class FeedRepository(private val supabase: SupabaseClient) {

    private val db get() = supabase.postgrest
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _changes = MutableSharedFlow<FeedChange>(extraBufferCapacity = 16)
    val changes: SharedFlow<FeedChange> = _changes.asSharedFlow()

    val myId: String get() = supabase.auth.currentUserOrNull()?.id ?: error("Not signed in")

    // ------------------------------------------------------------------ posts

    /** Newest first. Pass the last post's createdAt as [before] to load the next page. */
    suspend fun loadPage(village: String?, before: String?, pageSize: Int = PAGE_SIZE): List<FeedPost> =
        db.from("posts_feed").select {
            filter {
                if (village != null) eq("village", village)
                if (before != null) lt("created_at", before)
            }
            order("created_at", Order.DESCENDING)
            limit(pageSize.toLong())
        }.decodeList()

    /** One person's posts (the server hides them if their account is private and I don't follow). */
    suspend fun postsBy(authorId: String, before: String? = null, pageSize: Int = 30): List<FeedPost> =
        db.from("posts_feed").select {
            filter {
                eq("author_id", authorId)
                if (before != null) lt("created_at", before)
            }
            order("created_at", Order.DESCENDING)
            limit(pageSize.toLong())
        }.decodeList()

    suspend fun savedPosts(): List<FeedPost> =
        db.from("posts_feed").select {
            filter { eq("saved_by_me", true) }
            order("created_at", Order.DESCENDING)
            limit(200)
        }.decodeList()

    suspend fun getPost(postId: String): FeedPost? =
        db.from("posts_feed").select { filter { eq("id", postId) } }.decodeSingleOrNull()

    suspend fun createPost(body: String, village: String?, imageJpeg: ByteArray?): FeedPost {
        val imageUrl = imageJpeg?.let { uploadImage(it) }
        val created = try {
            db.from("posts").insert(NewPost(body.trim(), imageUrl, village)) { select(Columns.list("id")) }.decodeSingle<IdOnly>()
        } catch (e: Exception) {
            // Don't leave the photo behind if the post itself was refused (e.g. rate limit).
            imageUrl?.let { url -> runCatching { supabase.storage.from(POST_BUCKET).delete(pathFromPublicUrl(url)) } }
            throw e
        }
        val post = getPost(created.id) ?: error("Post not found after creating it")
        _changes.tryEmit(FeedChange.Created(post))
        return post
    }

    /** The server queues the photo for deletion from storage when the row goes. */
    suspend fun deletePost(post: FeedPost) {
        db.from("posts").delete { filter { eq("id", post.id) } }
        _changes.tryEmit(FeedChange.Deleted(post.id))
    }

    suspend fun setLiked(postId: String, liked: Boolean) {
        if (liked) {
            db.from("post_likes").upsert(buildJsonObject { put("post_id", postId); put("user_id", myId) }) { ignoreDuplicates = true }
        } else {
            db.from("post_likes").delete { filter { eq("post_id", postId); eq("user_id", myId) } }
        }
    }

    suspend fun setSaved(postId: String, saved: Boolean) {
        if (saved) {
            db.from("post_saves").upsert(buildJsonObject { put("post_id", postId); put("user_id", myId) }) { ignoreDuplicates = true }
        } else {
            db.from("post_saves").delete { filter { eq("post_id", postId); eq("user_id", myId) } }
        }
    }

    /** Who liked a post, newest first. */
    suspend fun likers(postId: String): List<PersonRow> =
        db.from("post_likes").select(
            Columns.raw("created_at, user:profiles!post_likes_user_id_fkey(id, full_name, username, avatar_url, village)")
        ) {
            filter { eq("post_id", postId) }
            order("created_at", Order.DESCENDING)
            limit(500)
        }.decodeList<LikeRow>().mapNotNull { it.user }

    /** Lets other screens (detail ↔ list ↔ profile) agree on counts and like/save state. */
    fun publish(post: FeedPost) { _changes.tryEmit(FeedChange.Updated(post)) }

    // ------------------------------------------------------------------ comments

    suspend fun comments(postId: String): List<Comment> =
        db.from("comments_feed").select {
            filter { eq("post_id", postId) }
            order("created_at", Order.ASCENDING)
            limit(1000)
        }.decodeList()

    suspend fun addComment(postId: String, body: String, parentId: String? = null): Comment {
        val id = db.from("comments").insert(NewComment(postId, body.trim(), parentId)) { select(Columns.list("id")) }
            .decodeSingle<IdOnly>().id
        return db.from("comments_feed").select { filter { eq("id", id) } }.decodeSingle()
    }

    suspend fun deleteComment(commentId: String) {
        db.from("comments").delete { filter { eq("id", commentId) } }
    }

    suspend fun setCommentLiked(commentId: String, liked: Boolean) {
        if (liked) {
            db.from("comment_likes").upsert(buildJsonObject { put("comment_id", commentId); put("user_id", myId) }) { ignoreDuplicates = true }
        } else {
            db.from("comment_likes").delete { filter { eq("comment_id", commentId); eq("user_id", myId) } }
        }
    }

    // ------------------------------------------------------------------ live

    /**
     * Post ids whose likes or comments just changed on the server (anyone's), so open screens
     * can refresh their counts. Shared: one realtime connection however many screens listen.
     */
    val livePostIds: SharedFlow<String> = channelFlow {
        val ch = supabase.channel("feed-live-${UUID.randomUUID()}")
        val likes = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "post_likes" }
        val comments = ch.postgresChangeFlow<PostgresAction.Insert>(schema = "public") { table = "comments" }
        launch {
            likes.collect { a ->
                val rec: JsonObject? = when (a) {
                    is PostgresAction.Insert -> a.record
                    is PostgresAction.Delete -> a.oldRecord
                    is PostgresAction.Update -> a.record
                    else -> null
                }
                rec?.get("post_id")?.jsonPrimitive?.content?.let { send(it) }
            }
        }
        launch { comments.collect { a -> a.record["post_id"]?.jsonPrimitive?.content?.let { send(it) } } }
        try {
            ch.subscribe()
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { runCatching { supabase.realtime.removeChannel(ch) } }
        }
    }.shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 0)

    // ------------------------------------------------------------------ safety

    /** Hides everything this person posts from me (feed, comments, news, directory, group chats). */
    suspend fun blockUser(userId: String) {
        db.from("blocks").insert(buildJsonObject { put("blocked_id", userId) })
        _changes.tryEmit(FeedChange.AuthorBlocked(userId))
    }

    suspend fun report(targetType: String, targetId: String, reason: String) {
        db.from("reports").insert(NewReport(targetType, targetId, reason))
    }

    private suspend fun uploadImage(jpeg: ByteArray): String {
        val path = "$myId/post-${System.currentTimeMillis()}.jpg"
        val bucket = supabase.storage.from(POST_BUCKET)
        bucket.upload(path, jpeg) { contentType = ContentType.Image.JPEG }
        return bucket.publicUrl(path)
    }

    private fun pathFromPublicUrl(url: String) = url.substringAfter("/$POST_BUCKET/").substringBefore('?')

    @Serializable
    private data class IdOnly(val id: String)

    @Serializable
    private data class LikeRow(@SerialName("created_at") val createdAt: String? = null, val user: PersonRow? = null)

    companion object {
        const val PAGE_SIZE = 20
        private const val POST_BUCKET = "post-images"
    }
}
