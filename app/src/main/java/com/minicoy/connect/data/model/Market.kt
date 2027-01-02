package com.minicoy.connect.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

enum class BusinessKind(val key: String, val label: String, val plural: String) {
    Restaurant("restaurant", "Restaurant", "Restaurants"),
    Shop("shop", "Shop", "Shops"),
    Market("market", "Market", "Markets");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Shop
    }
}

/** Minicoy keeps Indian Standard Time; opening hours are always judged in it. */
val IslandZone: ZoneId = ZoneId.of("Asia/Kolkata")

@Serializable
data class Business(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    val kind: String,
    val category: String? = null,
    val name: String,
    val village: String? = null,
    val about: String? = null,
    val phone: String? = null,
    val whatsapp: String? = null,
    @SerialName("opens_at") val opensAt: String? = null,
    @SerialName("closes_at") val closesAt: String? = null,
    @SerialName("closed_days") val closedDays: List<Int> = emptyList(),
    val photos: List<String> = emptyList(),
    @SerialName("accepts_orders") val acceptsOrders: Boolean = true,
    val verified: Boolean = false,
    /** pending / approved / rejected: only approved businesses show to everyone. */
    val status: String = "approved",
    @SerialName("review_note") val reviewNote: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    val owner: CommentAuthor? = null,
) {
    val type: BusinessKind get() = BusinessKind.of(kind)
    /** What it is, in words: its category, or the plain kind for businesses added before there were categories. */
    val label: String get() = Categories.of(category)?.label ?: type.label
    val group: BusinessGroup get() = Categories.of(category)?.group ?: if (isRestaurant) BusinessGroup.Food else BusinessGroup.Shops
    val isRestaurant: Boolean get() = type == BusinessKind.Restaurant
    val cover: String? get() = photos.firstOrNull()

    /** true / false when hours are set, null when the owner hasn't given hours. */
    fun isOpen(now: ZonedDateTime = ZonedDateTime.now(IslandZone)): Boolean? {
        // closed_days uses 0 = Sunday … 6 = Saturday.
        val today = now.dayOfWeek.value % 7
        if (today in closedDays) return false
        val o = opensAt?.let(::parseTime) ?: return null
        val c = closesAt?.let(::parseTime) ?: return null
        val t = now.toLocalTime()
        return if (c > o) t >= o && t < c else t >= o || t < c   // closes after midnight
    }

    fun hoursLabel(): String? {
        val o = opensAt?.let(::parseTime) ?: return null
        val c = closesAt?.let(::parseTime) ?: return null
        val days = if (closedDays.isEmpty()) "Every day" else "Closed " + closedDays.sorted().joinToString(", ") { DayNames[it] }
        return "${clock(o)} – ${clock(c)} · $days"
    }

    companion object {
        val DayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        fun parseTime(raw: String): LocalTime? = runCatching { LocalTime.parse(raw.take(8)) }.getOrNull()
        fun clock(t: LocalTime): String {
            val h = t.hour % 12
            return "${if (h == 0) 12 else h}${if (t.minute != 0) ":%02d".format(t.minute) else ""} ${if (t.hour < 12) "am" else "pm"}"
        }
    }
}

@Serializable
data class BusinessInput(
    val kind: String,
    val category: String,
    val name: String,
    val village: String?,
    val about: String?,
    val phone: String?,
    val whatsapp: String?,
    @SerialName("opens_at") val opensAt: String?,
    @SerialName("closes_at") val closesAt: String?,
    @SerialName("closed_days") val closedDays: List<Int>,
    val photos: List<String>,
    @SerialName("accepts_orders") val acceptsOrders: Boolean,
)

@Serializable
data class BusinessItem(
    val id: String,
    @SerialName("business_id") val businessId: String,
    val name: String,
    val description: String? = null,
    val price: Double,
    val unit: String? = null,
    val section: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    val available: Boolean = true,
    val sort: Int = 0,
)

@Serializable
data class ItemInput(
    @SerialName("business_id") val businessId: String,
    val name: String,
    val description: String?,
    val price: Double,
    val unit: String?,
    val section: String?,
    @SerialName("photo_url") val photoUrl: String?,
    val available: Boolean,
)

/** Just enough of a business to label an offer or an order. */
@Serializable
data class BusinessMini(
    val id: String = "",
    val name: String = "",
    val kind: String = "shop",
    val village: String? = null,
    val photos: List<String> = emptyList(),
    val phone: String? = null,
    @SerialName("owner_id") val ownerId: String = "",
)

@Serializable
data class Offer(
    val id: String,
    @SerialName("business_id") val businessId: String,
    val title: String,
    val details: String? = null,
    val badge: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("starts_at") val startsAt: String = "",
    @SerialName("ends_at") val endsAt: String,
    val business: BusinessMini? = null,
)

@Serializable
data class OfferInput(
    @SerialName("business_id") val businessId: String,
    val title: String,
    val details: String?,
    val badge: String?,
    @SerialName("photo_url") val photoUrl: String?,
    @SerialName("ends_at") val endsAt: String,
)

enum class OrderStatus(val key: String, val label: String) {
    Placed("placed", "Waiting for the restaurant"),
    Accepted("accepted", "Being prepared"),
    Ready("ready", "Ready to collect"),
    Collected("collected", "Collected"),
    Rejected("rejected", "Not accepted"),
    Cancelled("cancelled", "Cancelled");

    val open: Boolean get() = this == Placed || this == Accepted || this == Ready

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Placed
    }
}

@Serializable
data class OrderLine(val name: String, val price: Double, val qty: Int)

@Serializable
data class Order(
    val id: String,
    @SerialName("business_id") val businessId: String,
    @SerialName("customer_id") val customerId: String,
    val status: String,
    val note: String? = null,
    @SerialName("reject_reason") val rejectReason: String? = null,
    val code: String = "",
    val total: Double = 0.0,
    @SerialName("item_count") val itemCount: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("accepted_at") val acceptedAt: String? = null,
    @SerialName("ready_at") val readyAt: String? = null,
    @SerialName("closed_at") val closedAt: String? = null,
    val items: List<OrderLine> = emptyList(),
    val business: BusinessMini? = null,
    val customer: CommentAuthor? = null,
) {
    val state: OrderStatus get() = OrderStatus.of(status)
}

/** "₹40" or "₹42.50". */
fun rupees(v: Double): String = if (v % 1.0 == 0.0) "₹${v.toLong()}" else "₹%.2f".format(v)
