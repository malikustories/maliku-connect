package com.minicoy.connect.data

import com.minicoy.connect.data.model.DirectoryEntry
import com.minicoy.connect.data.model.DirectoryInput
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed interface DirectoryChange {
    data class Saved(val entry: DirectoryEntry) : DirectoryChange
    data class Deleted(val id: String) : DirectoryChange
}

/**
 * The island directory is small (hundreds of listings at most), so the app loads all of it
 * once and searches on the phone: instant results, and it keeps working on a weak signal.
 */
class DirectoryRepository(private val supabase: SupabaseClient) {

    private val _changes = MutableSharedFlow<DirectoryChange>(extraBufferCapacity = 16)
    val changes: SharedFlow<DirectoryChange> = _changes.asSharedFlow()

    private val table get() = supabase.postgrest.from("directory_entries")

    suspend fun all(): List<DirectoryEntry> = table.select(COLUMNS) {
        order("verified", Order.DESCENDING)
        order("name", Order.ASCENDING)
        limit(MAX_ENTRIES.toLong())
    }.decodeList()

    suspend fun get(id: String): DirectoryEntry? =
        table.select(COLUMNS) { filter { eq("id", id) } }.decodeSingleOrNull()

    suspend fun create(input: DirectoryInput): DirectoryEntry =
        table.insert(input) { select(COLUMNS) }.decodeSingle<DirectoryEntry>().also { emitSaved(it) }

    suspend fun update(id: String, input: DirectoryInput): DirectoryEntry =
        table.update(input) {
            select(COLUMNS)
            filter { eq("id", id) }
        }.decodeSingle<DirectoryEntry>().also { emitSaved(it) }

    suspend fun setVerified(id: String, verified: Boolean): DirectoryEntry =
        table.update(buildJsonObject { put("verified", verified) }) {
            select(COLUMNS)
            filter { eq("id", id) }
        }.decodeSingle<DirectoryEntry>().also { emitSaved(it) }

    suspend fun delete(id: String) {
        table.delete { filter { eq("id", id) } }
        _changes.tryEmit(DirectoryChange.Deleted(id))
    }

    private fun emitSaved(e: DirectoryEntry) {
        _changes.tryEmit(DirectoryChange.Saved(e))
    }

    companion object {
        const val MAX_ENTRIES = 1000
        private val COLUMNS = Columns.raw(
            "id, owner_id, name, category, village, phone, whatsapp, description, verified, created_at, " +
                "owner:profiles!directory_entries_owner_id_fkey(full_name, username, avatar_url)"
        )
    }
}
