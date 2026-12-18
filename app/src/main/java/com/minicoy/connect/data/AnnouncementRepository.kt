package com.minicoy.connect.data

import com.minicoy.connect.data.model.Announcement
import com.minicoy.connect.data.model.AnnouncementInput
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.OffsetDateTime
import java.time.ZoneOffset

sealed interface NewsChange {
    data class Saved(val item: Announcement) : NewsChange
    data class Deleted(val id: String) : NewsChange
}

class AnnouncementRepository(private val supabase: SupabaseClient) {

    private val _changes = MutableSharedFlow<NewsChange>(extraBufferCapacity = 16)
    val changes: SharedFlow<NewsChange> = _changes.asSharedFlow()

    private val table get() = supabase.postgrest.from("announcements")

    /** Pinned notices, newest first. */
    suspend fun pinned(category: String?): List<Announcement> = table.select(COLUMNS) {
        filter {
            eq("pinned", true)
            if (category != null) eq("category", category)
        }
        order("created_at", Order.DESCENDING)
        limit(20)
    }.decodeList()

    /** Events that haven't started yet (or started within the last 6 hours), soonest first. */
    suspend fun upcomingEvents(): List<Announcement> = table.select(COLUMNS) {
        filter {
            eq("category", "event")
            gte("event_at", OffsetDateTime.now(ZoneOffset.UTC).minusHours(6).toString())
        }
        order("event_at", Order.ASCENDING)
        limit(10)
    }.decodeList()

    /** Home screen: the newest notices of any kind (pinned ones are sorted first by the caller). */
    suspend fun latest(limit: Int = 8): List<Announcement> = table.select(COLUMNS) {
        order("created_at", Order.DESCENDING)
        limit(limit.toLong())
    }.decodeList()

    /** Unpinned notices, newest first; pass the last item's createdAt to page. */
    suspend fun page(category: String?, before: String?): List<Announcement> = table.select(COLUMNS) {
        filter {
            eq("pinned", false)
            if (category != null) eq("category", category)
            if (before != null) lt("created_at", before)
        }
        order("created_at", Order.DESCENDING)
        limit(PAGE_SIZE.toLong())
    }.decodeList()

    suspend fun get(id: String): Announcement? =
        table.select(COLUMNS) { filter { eq("id", id) } }.decodeSingleOrNull()

    suspend fun create(input: AnnouncementInput): Announcement {
        val item = table.insert(input) { select(COLUMNS) }.decodeSingle<Announcement>()
        _changes.tryEmit(NewsChange.Saved(item))
        return item
    }

    suspend fun update(id: String, input: AnnouncementInput): Announcement {
        val item = table.update(input) {
            select(COLUMNS)
            filter { eq("id", id) }
        }.decodeSingle<Announcement>()
        _changes.tryEmit(NewsChange.Saved(item))
        return item
    }

    suspend fun setPinned(id: String, pinned: Boolean): Announcement {
        val item = table.update(buildJsonObject { put("pinned", pinned) }) {
            select(COLUMNS)
            filter { eq("id", id) }
        }.decodeSingle<Announcement>()
        _changes.tryEmit(NewsChange.Saved(item))
        return item
    }

    suspend fun delete(id: String) {
        table.delete { filter { eq("id", id) } }
        _changes.tryEmit(NewsChange.Deleted(id))
    }

    companion object {
        const val PAGE_SIZE = 20
        private val COLUMNS = Columns.raw(
            "id, author_id, category, title, body, event_at, pinned, created_at, official, " +
                "author:profiles!announcements_author_id_fkey(full_name, username, avatar_url)"
        )
    }
}
