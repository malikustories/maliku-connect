package com.minicoy.connect.admin.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// ---------------------------------------------------------------------- models

@Serializable
data class Count(val day: String? = null, val version: String? = null, val village: String? = null, val count: Int = 0)

@Serializable
data class Dashboard(
    @SerialName("installs_total") val installsTotal: Int = 0,
    @SerialName("active_today") val activeToday: Int = 0,
    @SerialName("active_7d") val active7d: Int = 0,
    @SerialName("active_30d") val active30d: Int = 0,
    @SerialName("installs_by_day") val installsByDay: List<Count> = emptyList(),
    val versions: List<Count> = emptyList(),
    @SerialName("users_total") val usersTotal: Int = 0,
    @SerialName("users_new_7d") val usersNew7d: Int = 0,
    @SerialName("users_online_24h") val usersOnline24h: Int = 0,
    @SerialName("users_suspended") val usersSuspended: Int = 0,
    @SerialName("by_village") val byVillage: List<Count> = emptyList(),
    @SerialName("posts_total") val postsTotal: Int = 0,
    @SerialName("posts_7d") val posts7d: Int = 0,
    @SerialName("comments_total") val commentsTotal: Int = 0,
    @SerialName("messages_7d") val messages7d: Int = 0,
    @SerialName("orders_total") val ordersTotal: Int = 0,
    @SerialName("orders_7d") val orders7d: Int = 0,
    @SerialName("businesses_pending") val businessesPending: Int = 0,
    @SerialName("businesses_approved") val businessesApproved: Int = 0,
    @SerialName("listings_active") val listingsActive: Int = 0,
    @SerialName("reports_open") val reportsOpen: Int = 0,
    @SerialName("push_devices") val pushDevices: Int = 0,
)

@Serializable
data class Person(
    @SerialName("full_name") val fullName: String? = null,
    val username: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class Business(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    val kind: String,
    val name: String,
    val village: String? = null,
    val about: String? = null,
    val phone: String? = null,
    val whatsapp: String? = null,
    val photos: List<String> = emptyList(),
    val status: String = "pending",
    @SerialName("review_note") val reviewNote: String? = null,
    val verified: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    val owner: Person? = null,
)

@Serializable
data class Report(
    val id: String,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    val reason: String? = null,
    val status: String = "open",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("reporter_name") val reporterName: String? = null,
    @SerialName("author_id") val authorId: String? = null,
    @SerialName("author_name") val authorName: String? = null,
    @SerialName("author_suspended") val authorSuspended: Boolean? = null,
    val preview: String? = null,
    @SerialName("target_exists") val targetExists: Boolean = true,
    @SerialName("report_count") val reportCount: Int = 1,
)

@Serializable
data class Member(
    val id: String,
    @SerialName("full_name") val fullName: String? = null,
    val username: String? = null,
    val village: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val role: String = "member",
    val suspended: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    val posts: Int = 0,
)

@Serializable
data class AppConfig(
    @SerialName("latest_version_code") val latestVersionCode: Int = 1,
    @SerialName("latest_version_name") val latestVersionName: String = "",
    @SerialName("min_version_code") val minVersionCode: Int = 1,
    @SerialName("apk_url") val apkUrl: String = "",
    @SerialName("release_notes") val releaseNotes: String? = null,
    @SerialName("banner_text") val bannerText: String? = null,
    @SerialName("banner_link") val bannerLink: String? = null,
    @SerialName("maintenance_message") val maintenanceMessage: String? = null,
    val features: JsonObject = JsonObject(emptyMap()),
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class Broadcast(val id: Long, val title: String, val body: String, @SerialName("created_at") val createdAt: String = "")

class NotOwnerException : Exception("This app is only for the Minicoy Connect owner account.")

// ---------------------------------------------------------------------- repository

/**
 * Every admin action. The server checks the owner on each call (private.is_owner()),
 * so this app holds no special keys: a copied APK can't do anything with another account.
 */
/** A row of the Emergency & useful numbers list shown in the main app. */
@Serializable
data class UsefulNumber(
    val id: String? = null,
    val category: String = "emergency",
    val name: String = "",
    val phone: String = "",
    val note: String? = null,
    val village: String? = null,
    val sort: Int = 100,
)

/** Keys match the database check constraint; labels match the main app. */
val NumberCategories = listOf(
    "emergency" to "Emergency",
    "health" to "Hospital & health",
    "police" to "Police & safety",
    "auto" to "Auto stands",
    "utilities" to "Power & water",
    "travel" to "Port & travel",
    "other" to "Other",
)

class AdminRepository(private val supabase: SupabaseClient) {

    // ------------------------------------------------------------------ useful numbers
    suspend fun usefulNumbers(): List<UsefulNumber> = db.from("useful_numbers").select {
        order("category", Order.ASCENDING)
        order("sort", Order.ASCENDING)
        order("name", Order.ASCENDING)
    }.decodeList()

    suspend fun saveNumber(n: UsefulNumber) {
        val row = buildJsonObject {
            put("category", n.category)
            put("name", n.name.trim())
            put("phone", n.phone.trim())
            put("note", n.note?.trim()?.ifBlank { null })
            put("village", n.village?.trim()?.ifBlank { null })
            put("sort", n.sort)
        }
        if (n.id == null) db.from("useful_numbers").insert(row)
        else db.from("useful_numbers").update(row) { filter { eq("id", n.id) } }
    }

    suspend fun deleteNumber(id: String) { db.from("useful_numbers").delete { filter { eq("id", id) } } }

    private val db get() = supabase.postgrest

    /** The signed-in owner's own id: the app never offers to suspend or demote this account. */
    val myId: String? get() = supabase.auth.currentUserOrNull()?.id

    /** Waits for the saved session to load from the phone, then says whether there is one. */
    suspend fun restoreSession(): Boolean {
        supabase.auth.awaitInitialization()
        return supabase.auth.currentSessionOrNull() != null
    }

    suspend fun signIn(email: String, password: String) {
        supabase.auth.signInWith(Email) { this.email = email.trim(); this.password = password }
        if (!isOwner()) {
            supabase.auth.signOut()
            throw NotOwnerException()
        }
    }

    suspend fun signOut() = runCatching { supabase.auth.signOut() }

    suspend fun isOwner(): Boolean = db.rpc("am_i_owner").decodeAs<Boolean>()

    // dashboard
    suspend fun dashboard(): Dashboard = db.rpc("admin_dashboard").decodeAs()

    // businesses
    suspend fun businesses(status: String): List<Business> = db.from("businesses").select(BUSINESS_COLUMNS) {
        filter { eq("status", status) }
        order("created_at", if (status == "pending") Order.ASCENDING else Order.DESCENDING)
        limit(200)
    }.decodeList()

    suspend fun review(id: String, approve: Boolean, note: String?) {
        db.rpc("admin_review_business", buildJsonObject {
            put("business", id); put("approve", approve); put("note", note)
        })
    }

    suspend fun setVerified(id: String, value: Boolean) {
        db.from("businesses").update(buildJsonObject { put("verified", value) }) { filter { eq("id", id) } }
    }

    suspend fun deleteBusiness(id: String) {
        db.from("businesses").delete { filter { eq("id", id) } }
    }

    // reports
    suspend fun reports(includeClosed: Boolean): List<Report> =
        db.rpc("staff_report_queue", buildJsonObject { put("include_closed", includeClosed) }).decodeList()

    suspend fun resolve(reportId: String, action: String) {
        db.rpc("resolve_report", buildJsonObject { put("report_id", reportId); put("action", action) })
    }

    // users
    suspend fun users(search: String?): List<Member> =
        db.rpc("admin_users", buildJsonObject { put("search", search?.takeIf { it.isNotBlank() }); put("lim", 100) }).decodeList()

    suspend fun setSuspended(userId: String, value: Boolean) {
        db.rpc("set_suspended", buildJsonObject { put("target", userId); put("value", value) })
    }

    suspend fun setRole(userId: String, role: String) {
        db.rpc("set_user_role", buildJsonObject { put("target", userId); put("new_role", role) })
    }

    // settings
    suspend fun config(): AppConfig = db.from("app_config").select { filter { eq("id", 1) } }.decodeSingle()

    suspend fun saveConfig(c: AppConfig) {
        db.from("app_config").update(buildJsonObject {
            put("latest_version_code", c.latestVersionCode)
            put("latest_version_name", c.latestVersionName.trim())
            put("min_version_code", c.minVersionCode)
            put("apk_url", c.apkUrl.trim())
            put("release_notes", c.releaseNotes?.trim()?.ifBlank { null })
            put("banner_text", c.bannerText?.trim()?.ifBlank { null })
            put("banner_link", c.bannerLink?.trim()?.ifBlank { null })
            put("maintenance_message", c.maintenanceMessage?.trim()?.ifBlank { null })
            put("features", c.features)
        }) { filter { eq("id", 1) } }
    }

    // broadcast
    suspend fun broadcast(title: String, body: String) {
        db.rpc("admin_broadcast", buildJsonObject { put("title", title.trim()); put("body", body.trim()) })
    }

    suspend fun broadcasts(): List<Broadcast> = db.rpc("admin_broadcasts").decodeList()

    companion object {
        private val BUSINESS_COLUMNS = Columns.raw(
            "id, owner_id, kind, name, village, about, phone, whatsapp, photos, status, review_note, verified, created_at, " +
                "owner:profiles!businesses_owner_id_fkey(full_name, username, avatar_url)"
        )
    }
}

/** Features map helpers (missing key = on). */
fun JsonObject.featureOn(key: String): Boolean =
    (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: true

fun JsonObject.withFeature(key: String, on: Boolean): JsonObject =
    JsonObject(this.toMutableMap().apply { put(key, kotlinx.serialization.json.JsonPrimitive(on)) })

