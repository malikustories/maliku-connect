package com.minicoy.connect.data.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The groups a category belongs to, in the order the Market shows them. */
enum class BusinessGroup(val key: String, val label: String) {
    Food("food", "Food"), Shops("shops", "Shops"), Made("made", "Made on the island"), Fresh("fresh", "Fish and farm"),
    Services("services", "Services"), Travel("travel", "Travel and stay"), Other("other", "Other");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Other }
}

@Serializable
data class BusinessCategory(
    val key: String,
    val label: String,
    val grp: String = "other",
    val sort: Int = 500,
    @SerialName("takes_orders") val takesOrders: Boolean = false,
    val active: Boolean = true,
) {
    val group: BusinessGroup get() = BusinessGroup.of(grp)
}

/** The categories in force. They come from the server and are saved on the phone; these are the ones built in. */
object Categories {
    private fun c(key: String, label: String, grp: String, sort: Int, orders: Boolean = false) = BusinessCategory(key, label, grp, sort, orders)
    private val builtIn = listOf(
        c("restaurant", "Restaurant or café", "food", 10, true), c("home_kitchen", "Home kitchen", "food", 20, true), c("bakery", "Bakery and sweets", "food", 30, true), c("juice_snacks", "Juice and snacks", "food", 40, true),
        c("grocery", "Grocery", "shops", 110), c("clothes", "Clothes and tailoring", "shops", 120), c("electronics", "Mobiles and electronics", "shops", 130), c("hardware", "Hardware and building", "shops", 140),
        c("stationery", "Stationery and gifts", "shops", 150), c("medical", "Medical shop", "shops", 160),
        c("handmade", "Handmade and crafts", "made", 210), c("tuna_products", "Tuna products (mas, pickle)", "made", 220), c("coconut", "Coconut products", "made", 230),
        c("fish", "Fish seller", "fresh", 310), c("vegetables", "Vegetables and eggs", "fresh", 320),
        c("beauty", "Beauty and mehndi", "services", 410), c("repairs", "Repairs (AC, mobile, bike)", "services", 420), c("electrician", "Electrician and plumber", "services", 430),
        c("photography", "Photography and events", "services", 440), c("tuition", "Tuition and classes", "services", 450), c("printing", "Printing and online forms", "services", 460),
        c("auto", "Auto and bike hire", "travel", 510), c("boat_trips", "Boat trips", "travel", 520), c("homestay", "Homestay and rooms", "travel", 530), c("other", "Other", "other", 900),
    )
    var all by mutableStateOf(builtIn)
        private set

    fun use(list: List<BusinessCategory>) { if (list.isNotEmpty()) all = list.sortedWith(compareBy({ it.sort }, { it.label })) }
    fun of(key: String?): BusinessCategory? = key?.let { k -> all.firstOrNull { it.key == k } }
    fun inGroup(g: BusinessGroup) = all.filter { it.active && it.group == g }
}
