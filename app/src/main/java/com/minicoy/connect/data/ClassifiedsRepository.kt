package com.minicoy.connect.data

import com.minicoy.connect.data.model.CommentAuthor
import com.minicoy.connect.data.model.NewReport
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

/** The four sections that share the listings engine, and the kinds inside each. */
enum class ClassifiedGroup(val key: String, val title: String, val kinds: List<String>) {
    Sell("sell", "Buy & sell", listOf("sell")),
    Catch("catch", "Today's catch", listOf("catch")),
    LostFound("lostfound", "Lost & found", listOf("lost", "found")),
    Jobs("jobs", "Jobs & services", listOf("hiring", "offering"));

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Sell
        fun ofKind(kind: String) = entries.first { kind in it.kinds }
    }
}

object SellCategories {
    val all = listOf("fish" to "Fish", "boats" to "Boats", "bikes" to "Bikes", "phones" to "Phones", "other" to "Other")
    fun label(key: String?) = all.firstOrNull { it.first == key }?.second ?: "Other"
}

fun kindLabel(kind: String) = when (kind) {
    "sell" -> "For sale"; "catch" -> "Today's catch"; "lost" -> "Lost"; "found" -> "Found"
    "hiring" -> "Hiring"; "offering" -> "Offering a service"; else -> kind
}

@Serializable
data class Classified(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    val kind: String,
    val title: String,
    val details: String? = null,
    val category: String? = null,
    val price: Double? = null,
    @SerialName("price_unit") val priceUnit: String? = null,
    val quantity: String? = null,
    val village: String? = null,
    val place: String? = null,
    val phone: String? = null,
    val whatsapp: String? = null,
    val photos: List<String> = emptyList(),
    val status: String = "open",
    @SerialName("expires_at") val expiresAt: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val owner: CommentAuthor? = null,
) {
    val open: Boolean get() = status == "open"
    val expired: Boolean get() = runCatching { OffsetDateTime.parse(expiresAt).isBefore(OffsetDateTime.now()) }.getOrDefault(false)
    val live: Boolean get() = open && !expired
}

@Serializable
data class ClassifiedInput(
    val kind: String,
    val title: String,
    val details: String?,
    val category: String?,
    val price: Double?,
    @SerialName("price_unit") val priceUnit: String?,
    val quantity: String?,
    val village: String?,
    val place: String?,
    val phone: String?,
    val whatsapp: String?,
    val photos: List<String>,
)

/** Buy & sell, Today's catch, Lost & found and Jobs: one table, one set of rules. */
class ClassifiedsRepository(private val supabase: SupabaseClient) {
    private val db get() = supabase.postgrest
    val myId: String get() = supabase.auth.currentUserOrNull()?.id ?: error("Not signed in")

    private val _changes = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** Ids of listings saved, changed or deleted in this app, so open lists refresh. */
    val changes: SharedFlow<String> = _changes.asSharedFlow()

    /** Live listings in a section, newest first (paged by created_at). */
    suspend fun list(group: ClassifiedGroup, before: String? = null): List<Classified> = db.from(TABLE).select(COLUMNS) {
        filter {
            isIn("kind", group.kinds)
            eq("status", "open")
            gt("expires_at", OffsetDateTime.now(ZoneOffset.UTC).toString())
            if (before != null) lt("created_at", before)
        }
        order("created_at", Order.DESCENDING)
        limit(PAGE.toLong())
    }.decodeList()

    /** My own listings in a section, including sold, resolved and ended ones. */
    suspend fun mine(group: ClassifiedGroup): List<Classified> = db.from(TABLE).select(COLUMNS) {
        filter { isIn("kind", group.kinds); eq("owner_id", myId) }
        order("created_at", Order.DESCENDING)
        limit(100)
    }.decodeList()

    suspend fun get(id: String): Classified? = db.from(TABLE).select(COLUMNS) { filter { eq("id", id) } }.decodeSingleOrNull()

    suspend fun save(id: String?, input: ClassifiedInput): Classified {
        val saved = if (id == null) db.from(TABLE).insert(input) { select(COLUMNS) }.decodeSingle<Classified>()
        else db.from(TABLE).update(input) { select(COLUMNS); filter { eq("id", id) } }.decodeSingle<Classified>()
        _changes.tryEmit(saved.id)
        return saved
    }

    suspend fun setStatus(id: String, status: String) {
        db.from(TABLE).update(buildJsonObject { put("status", status) }) { filter { eq("id", id) } }
        _changes.tryEmit(id)
    }

    suspend fun delete(id: String) {
        db.from(TABLE).delete { filter { eq("id", id) } }
        _changes.tryEmit(id)
    }

    suspend fun report(id: String, reason: String) { db.from("reports").insert(NewReport("classified", id, reason)) }

    suspend fun uploadPhoto(jpeg: ByteArray): String {
        val path = "$myId/listing-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}.jpg"
        val bucket = supabase.storage.from("market")
        bucket.upload(path, jpeg) { contentType = ContentType.Image.JPEG }
        return bucket.publicUrl(path)
    }

    suspend fun discardPhoto(url: String) {
        val path = url.substringAfter("/storage/v1/object/public/market/", "")
        if (path.isNotEmpty()) runCatching { supabase.storage.from("market").delete(path) }
    }

    companion object {
        const val PAGE = 30
        private const val TABLE = "classifieds"
        private val COLUMNS = Columns.raw(
            "id, owner_id, kind, title, details, category, price, price_unit, quantity, village, place, phone, whatsapp, photos, status, expires_at, created_at, " +
                "owner:profiles!classifieds_owner_id_fkey(full_name, username, avatar_url)"
        )
    }
}
