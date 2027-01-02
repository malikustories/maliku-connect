package com.minicoy.connect.data

import com.minicoy.connect.data.model.Business
import com.minicoy.connect.data.model.BusinessInput
import com.minicoy.connect.data.model.BusinessItem
import com.minicoy.connect.data.model.ItemInput
import com.minicoy.connect.data.model.NewReport
import com.minicoy.connect.data.model.Offer
import com.minicoy.connect.data.model.OfferInput
import com.minicoy.connect.data.model.Order
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order as Sort
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

/** Something changed in the market; open screens reload the parts they show. */
sealed interface MarketChange {
    data class BusinessSaved(val id: String) : MarketChange
    data class BusinessDeleted(val id: String) : MarketChange
    data class ItemsChanged(val businessId: String) : MarketChange
    data class OffersChanged(val businessId: String) : MarketChange
    data class OrderChanged(val id: String) : MarketChange
}

/**
 * Businesses, their menus and products, offers and pickup orders. Orders are written only through
 * the server's place_order / set_order_status functions, which check every step.
 */
class MarketRepository(private val supabase: SupabaseClient, private val front: AppFront) {

    private val db get() = supabase.signedInDb
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val myId: String get() = supabase.myUserId

    private val _changes = MutableSharedFlow<MarketChange>(extraBufferCapacity = 32)
    val changes: SharedFlow<MarketChange> = _changes.asSharedFlow()

    // ------------------------------------------------------------------ businesses

    suspend fun businesses(): List<Business> = db.from("businesses").select(BUSINESS_COLUMNS) {
        filter { or { eq("status", "approved"); eq("owner_id", myId) } }
        order("verified", Sort.DESCENDING)
        order("name", Sort.ASCENDING)
        limit(500)
    }.decodeList()

    /** Live businesses, just enough to mention them. */
    suspend fun businessNames(): List<BusinessName> = db.from("businesses").select(Columns.raw("id, name, village")) {
        filter { eq("status", "approved") }
        order("verified", Sort.DESCENDING)
        limit(1000)
    }.decodeList()

    suspend fun categories(): List<com.minicoy.connect.data.model.BusinessCategory> = db.from("business_categories").select().decodeList()

    suspend fun business(id: String): Business? =
        db.from("businesses").select(BUSINESS_COLUMNS) { filter { eq("id", id) } }.decodeSingleOrNull()

    suspend fun myBusinesses(): List<Business> = db.from("businesses").select(BUSINESS_COLUMNS) {
        filter { eq("owner_id", myId) }
        order("created_at", Sort.ASCENDING)
    }.decodeList()

    suspend fun saveBusiness(id: String?, input: BusinessInput): Business {
        val saved = if (id == null) {
            db.from("businesses").insert(input) { select(BUSINESS_COLUMNS) }.decodeSingle<Business>()
        } else {
            db.from("businesses").update(input) {
                select(BUSINESS_COLUMNS)
                filter { eq("id", id) }
            }.decodeSingle<Business>()
        }
        _changes.tryEmit(MarketChange.BusinessSaved(saved.id))
        return saved
    }

    suspend fun setVerified(id: String, verified: Boolean) {
        db.from("businesses").update(buildJsonObject { put("verified", verified) }) { filter { eq("id", id) } }
        _changes.tryEmit(MarketChange.BusinessSaved(id))
    }

    suspend fun setAcceptsOrders(id: String, on: Boolean) {
        db.from("businesses").update(buildJsonObject { put("accepts_orders", on) }) { filter { eq("id", id) } }
        _changes.tryEmit(MarketChange.BusinessSaved(id))
    }

    /** Photos, items, offers and their files go with it (the server queues the files for deletion). */
    suspend fun deleteBusiness(id: String) {
        db.from("businesses").delete { filter { eq("id", id) } }
        _changes.tryEmit(MarketChange.BusinessDeleted(id))
    }

    /** Uploads a compressed JPEG into market/<my id>/… and returns its public address. */
    suspend fun uploadPhoto(jpeg: ByteArray, kind: String): String {
        val path = "$myId/$kind-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}.jpg"
        val bucket = supabase.storage.from(BUCKET)
        bucket.upload(path, jpeg) { contentType = ContentType.Image.JPEG }
        return bucket.publicUrl(path)
    }

    /** Removes a photo that was uploaded but never saved (the user backed out). */
    suspend fun discardPhoto(url: String) {
        val path = url.substringAfter("/storage/v1/object/public/$BUCKET/", "")
        if (path.isNotEmpty()) runCatching { supabase.storage.from(BUCKET).delete(path) }
    }

    // ------------------------------------------------------------------ items

    suspend fun items(businessId: String): List<BusinessItem> = db.from("business_items").select {
        filter { eq("business_id", businessId) }
        order("section", Sort.ASCENDING, nullsFirst = false)
        order("sort", Sort.ASCENDING)
        order("created_at", Sort.ASCENDING)
        limit(300)
    }.decodeList()

    suspend fun saveItem(id: String?, input: ItemInput): BusinessItem {
        val saved = if (id == null) {
            db.from("business_items").insert(input) { select() }.decodeSingle<BusinessItem>()
        } else {
            db.from("business_items").update(input) { select(); filter { eq("id", id) } }.decodeSingle<BusinessItem>()
        }
        _changes.tryEmit(MarketChange.ItemsChanged(input.businessId))
        return saved
    }

    suspend fun setAvailable(item: BusinessItem, available: Boolean) {
        db.from("business_items").update(buildJsonObject { put("available", available) }) { filter { eq("id", item.id) } }
        _changes.tryEmit(MarketChange.ItemsChanged(item.businessId))
    }

    suspend fun deleteItem(item: BusinessItem) {
        db.from("business_items").delete { filter { eq("id", item.id) } }
        _changes.tryEmit(MarketChange.ItemsChanged(item.businessId))
    }

    // ------------------------------------------------------------------ offers

    /** Offers that haven't ended, soonest-ending first. */
    suspend fun liveOffers(): List<Offer> = db.from("offers").select(OFFER_COLUMNS) {
        filter {
            gt("ends_at", nowUtc())
            lte("starts_at", nowUtc())
        }
        order("ends_at", Sort.ASCENDING)
        limit(60)
    }.decodeList()

    /** A business's offers; the owner also sees ended ones (kept 30 days). */
    suspend fun offersFor(businessId: String, includeEnded: Boolean): List<Offer> = db.from("offers").select(OFFER_COLUMNS) {
        filter {
            eq("business_id", businessId)
            if (!includeEnded) gt("ends_at", nowUtc())
        }
        order("ends_at", Sort.DESCENDING)
        limit(60)
    }.decodeList()

    suspend fun saveOffer(id: String?, input: OfferInput): Offer {
        val saved = if (id == null) {
            db.from("offers").insert(input) { select(OFFER_COLUMNS) }.decodeSingle<Offer>()
        } else {
            db.from("offers").update(input) { select(OFFER_COLUMNS); filter { eq("id", id) } }.decodeSingle<Offer>()
        }
        _changes.tryEmit(MarketChange.OffersChanged(input.businessId))
        return saved
    }

    suspend fun deleteOffer(offer: Offer) {
        db.from("offers").delete { filter { eq("id", offer.id) } }
        _changes.tryEmit(MarketChange.OffersChanged(offer.businessId))
    }

    // ------------------------------------------------------------------ orders

    /** Places a pickup order; prices are worked out on the server from the live menu. */
    suspend fun placeOrder(businessId: String, lines: Map<String, Int>, note: String): String {
        val result = db.rpc("place_order", buildJsonObject {
            put("business", businessId)
            put("items", buildJsonArray {
                lines.filterValues { it > 0 }.forEach { (item, qty) ->
                    add(buildJsonObject { put("item_id", item); put("qty", qty) })
                }
            })
            put("note", note.trim())
        })
        val id = result.data.trim().trim('"')
        _changes.tryEmit(MarketChange.OrderChanged(id))
        return id
    }

    suspend fun order(id: String): Order? =
        db.from("orders").select(ORDER_COLUMNS) { filter { eq("id", id) } }.decodeSingleOrNull()

    suspend fun myOrders(): List<Order> = db.from("orders").select(ORDER_COLUMNS) {
        filter { eq("customer_id", myId) }
        order("created_at", Sort.DESCENDING)
        limit(100)
    }.decodeList()

    suspend fun businessOrders(businessId: String): List<Order> = db.from("orders").select(ORDER_COLUMNS) {
        filter { eq("business_id", businessId) }
        order("created_at", Sort.DESCENDING)
        limit(150)
    }.decodeList()

    /** Number of orders waiting for my restaurants to accept, for the badge in the menu. */
    suspend fun waitingForMe(): Int {
        val mine = myBusinesses().filter { it.isRestaurant }.map { it.id }
        if (mine.isEmpty()) return 0
        return db.from("orders").select(Columns.raw("id")) {
            filter { isIn("business_id", mine); eq("status", "placed") }
        }.decodeList<JsonObject>().size
    }

    suspend fun setOrderStatus(id: String, status: String, reason: String? = null) {
        db.rpc("set_order_status", buildJsonObject {
            put("order_id", id)
            put("new_status", status)
            if (reason != null) put("reason", reason)
        })
        _changes.tryEmit(MarketChange.OrderChanged(id))
    }

    /**
     * Ids of orders that just changed on the server: new orders for my restaurants and status
     * updates on my own orders (the server only sends rows I'm allowed to see).
     * Null means the app was away and some changes were missed.
     */
    val liveOrderIds: SharedFlow<String?> = front.link<String?> { again ->
        val ch = supabase.channel("orders-live-${UUID.randomUUID()}")
        val flow = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "orders" }
        launch {
            flow.collect { a ->
                val rec: JsonObject? = when (a) {
                    is PostgresAction.Insert -> a.record
                    is PostgresAction.Update -> a.record
                    else -> null
                }
                rec?.get("id")?.jsonPrimitive?.content?.let { send(it) }
            }
        }
        supabase.hold(ch, again) { send(null) }
    }.shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 0)

    /** Waits, if need be, until the app is in front again, so nothing is fetched while nobody looks. */
    suspend fun awaitFront() = front.await()

    // ------------------------------------------------------------------ safety

    suspend fun report(targetType: String, targetId: String, reason: String) {
        db.from("reports").insert(NewReport(targetType, targetId, reason))
    }

    private fun nowUtc(): String = OffsetDateTime.now(ZoneOffset.UTC).toString()

    companion object {
        const val BUCKET = "market"
        private val BUSINESS_COLUMNS = Columns.raw(
            "id, owner_id, kind, category, name, village, about, phone, whatsapp, opens_at, closes_at, closed_days, photos, " +
                "accepts_orders, verified, status, review_note, created_at, owner:profiles!businesses_owner_id_fkey(full_name, username, avatar_url)"
        )
        private val OFFER_COLUMNS = Columns.raw(
            "id, business_id, title, details, badge, photo_url, starts_at, ends_at, " +
                "business:businesses!offers_business_id_fkey(id, name, kind, village, photos, phone, owner_id)"
        )
        private val ORDER_COLUMNS = Columns.raw(
            "id, business_id, customer_id, status, note, reject_reason, code, total, item_count, created_at, accepted_at, ready_at, closed_at, " +
                "items:order_items(name, price, qty), " +
                "business:businesses!orders_business_id_fkey(id, name, kind, village, photos, phone, owner_id), " +
                "customer:profiles!orders_customer_id_fkey(full_name, username, avatar_url)"
        )
    }
}
