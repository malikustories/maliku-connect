package com.minicoy.connect.data

import com.minicoy.connect.data.model.NewReport
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A photo or PDF on a ship update the owner posted by hand. */
@Serializable
data class ShipFile(val path: String, val name: String = "", val kind: String = "image") {
    val url: String get() = com.minicoy.connect.BuildConfig.SUPABASE_URL.trimEnd('/') + "/storage/v1/object/public/ships/" + path
}

@Serializable
data class ShipUpdate(
    val id: Long,
    @SerialName("posted_at") val postedAt: String,
    val body: String = "",
    @SerialName("doc_title") val docTitle: String? = null,
    @SerialName("is_schedule") val isSchedule: Boolean = false,
    @SerialName("mentions_minicoy") val mentionsMinicoy: Boolean = false,
    val source: String = "lakship",
    val files: List<ShipFile> = emptyList(),
) {
    /** Posted from the app's own team, not copied from Telegram. */
    val own: Boolean get() = source == "owner"
    val photos: List<ShipFile> get() = files.filter { it.kind == "image" }
    val pdfs: List<ShipFile> get() = files.filter { it.kind == "pdf" }

    /** The team's own PDF, or the post in Telegram (or the browser), where its PDF can be downloaded. */
    val link: String? get() = if (own) pdfs.firstOrNull()?.url else "https://t.me/lakport/$id"
}

@Serializable
data class Poll(
    val id: String,
    @SerialName("author_id") val authorId: String,
    @SerialName("author_name") val authorName: String = "",
    @SerialName("author_username") val authorUsername: String? = null,
    @SerialName("author_avatar") val authorAvatar: String? = null,
    val question: String,
    val options: List<String>,
    val village: String? = null,
    @SerialName("ends_at") val endsAt: String,
    @SerialName("created_at") val createdAt: String = "",
    val counts: List<Int> = emptyList(),
    val total: Int = 0,
    @SerialName("my_vote") val myVote: Int? = null,
) {
    val ended: Boolean get() = runCatching { java.time.OffsetDateTime.parse(endsAt).isBefore(java.time.OffsetDateTime.now()) }.getOrDefault(false)
}

@Serializable
private data class NewPoll(val question: String, val options: List<String>, val village: String?, @SerialName("ends_at") val endsAt: String)

@Serializable
data class BloodDonor(
    @SerialName("user_id") val userId: String,
    @SerialName("blood_group") val bloodGroup: String,
    val village: String? = null,
    val phone: String,
    val visible: Boolean = true,
    @SerialName("last_donated") val lastDonated: String? = null,
    val note: String? = null,
    val profile: com.minicoy.connect.data.model.CommentAuthor? = null,
)

@Serializable
data class DonorInput(
    @SerialName("user_id") val userId: String,
    @SerialName("blood_group") val bloodGroup: String,
    val village: String?,
    val phone: String,
    val visible: Boolean,
    @SerialName("last_donated") val lastDonated: String?,
    val note: String?,
)

/** A number from the Emergency & useful numbers list. Entered by the app owner in Minicoy Admin. */
@Serializable
data class UsefulNumber(
    val id: String,
    val category: String,
    val name: String,
    val phone: String,
    val note: String? = null,
    val village: String? = null,
    val sort: Int = 100,
)

/** Categories in display order; the keys match the database check constraint. */
object NumberCategories {
    val all = listOf(
        "emergency" to "Emergency",
        "health" to "Hospital & health",
        "police" to "Police & safety",
        "auto" to "Auto stands",
        "utilities" to "Power & water",
        "travel" to "Port & travel",
        "other" to "Other",
    )
    fun label(key: String) = all.firstOrNull { it.first == key }?.second ?: "Other"
}

object BloodGroups { val all = listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-") }

/** Ships (read from LakShip by the server), polls and the blood donor list. */
class IslandRepository(private val supabase: SupabaseClient) {
    private val db get() = supabase.signedInDb
    val myId: String get() = supabase.myUserId

    // ------------------------------------------------------------------ ships
    suspend fun shipUpdates(limit: Int = 100): List<ShipUpdate> = db.from("ship_updates").select {
        order("posted_at", Order.DESCENDING)
        limit(limit.toLong())
    }.decodeList()

    // ------------------------------------------------------------------ useful numbers
    suspend fun usefulNumbers(): List<UsefulNumber> = db.from("useful_numbers").select {
        order("sort", Order.ASCENDING)
        order("name", Order.ASCENDING)
    }.decodeList()

    // ------------------------------------------------------------------ polls
    suspend fun polls(): List<Poll> = db.rpc("poll_feed", buildJsonObject { put("max_items", 60) }).decodeList()

    suspend fun vote(pollId: String, option: Int) {
        db.from("poll_votes").insert(buildJsonObject { put("poll_id", pollId); put("option_idx", option) })
    }

    suspend fun createPoll(question: String, options: List<String>, village: String?, endsAtUtc: String) {
        db.from("polls").insert(NewPoll(question.trim(), options.map { it.trim() }, village, endsAtUtc))
    }

    suspend fun deletePoll(id: String) { db.from("polls").delete { filter { eq("id", id) } } }

    suspend fun report(type: String, id: String, reason: String) { db.from("reports").insert(NewReport(type, id, reason)) }

    // ------------------------------------------------------------------ blood donors
    suspend fun donors(): List<BloodDonor> = db.from("blood_donors").select(
        io.github.jan.supabase.postgrest.query.Columns.raw(
            "user_id, blood_group, village, phone, visible, last_donated, note, profile:profiles!blood_donors_user_id_fkey(full_name, username, avatar_url)"
        )
    ) {
        filter { eq("visible", true) }
        order("updated_at", Order.DESCENDING)
        limit(1000)
    }.decodeList()

    suspend fun myDonorCard(): BloodDonor? = db.from("blood_donors").select { filter { eq("user_id", myId) } }.decodeSingleOrNull()

    suspend fun saveDonor(input: DonorInput) { db.from("blood_donors").upsert(input) { onConflict = "user_id" } }

    suspend fun leaveDonors() { db.from("blood_donors").delete { filter { eq("user_id", myId) } } }
}
