package com.minicoy.connect.data

import com.minicoy.connect.data.model.Person
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class ReportItem(
    val id: String,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    val reason: String,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("reporter_name") val reporterName: String? = null,
    @SerialName("author_id") val authorId: String? = null,
    @SerialName("author_name") val authorName: String? = null,
    @SerialName("author_suspended") val authorSuspended: Boolean = false,
    val preview: String? = null,
    @SerialName("target_exists") val targetExists: Boolean = false,
    @SerialName("report_count") val reportCount: Int = 1,
)

@Serializable
data class TeamMember(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val village: String? = null,
    val role: String = "member",
    val suspended: Boolean = false,
)

@Serializable
data class BlockedPerson(
    @SerialName("blocked_id") val blockedId: String,
    val blocked: Person? = null,
)

/** Blocking, reports and team roles. The server checks every permission again. */
class ModerationRepository(private val supabase: SupabaseClient) {
    private val db get() = supabase.postgrest

    suspend fun blocked(): List<BlockedPerson> =
        db.from("blocks").select(
            Columns.raw("blocked_id, blocked:profiles!blocks_blocked_id_fkey(id, full_name, username, avatar_url, village)")
        ) { order("created_at", Order.DESCENDING) }.decodeList()

    suspend fun unblock(userId: String) {
        db.from("blocks").delete { filter { eq("blocked_id", userId) } }
    }

    suspend fun reports(includeClosed: Boolean): List<ReportItem> =
        db.rpc("staff_report_queue", buildJsonObject { put("include_closed", includeClosed) }).decodeList()

    /** action: "remove" (delete the content), "dismiss" or "reviewed". */
    suspend fun resolve(reportId: String, action: String) {
        db.rpc("resolve_report", buildJsonObject { put("report_id", reportId); put("action", action) })
    }

    suspend fun setSuspended(userId: String, value: Boolean) {
        db.rpc("set_suspended", buildJsonObject { put("target", userId); put("value", value) })
    }

    suspend fun setRole(userId: String, role: String) {
        db.rpc("set_user_role", buildJsonObject { put("target", userId); put("new_role", role) })
    }

    /** Staff when the query is empty, otherwise anyone matching the name or @username (staff-only on the server). */
    suspend fun team(query: String): List<TeamMember> =
        db.rpc("staff_people", buildJsonObject { put("q", query.trim()) }).decodeList()
}
