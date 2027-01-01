package com.minicoy.connect.data

import java.time.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A village's colours as set on the server. [symbol] is null when the emblem is drawn in the primary. */
data class VillageColours(val primary: Long, val secondary: Long, val tertiary: Long, val symbol: Long?)

/** A festive line at the top of Home, e.g. for Eid. */
data class Greeting(val text: String, val colour: Long, val motif: String, val from: LocalDate?, val until: LocalDate?) {
    fun shownOn(day: LocalDate) = (from == null || day >= from) && (until == null || day <= until)
}

/** A picture on Home with an optional title, text and link. */
data class HomePicture(val url: String, val title: String?, val text: String?, val link: String?, val until: LocalDate?) {
    fun shownOn(day: LocalDate) = until == null || day <= until
}

/**
 * How the app looks, as set on the server (app_config.design). It holds plain settings, never code.
 *
 * Every value is checked on its own: a colour that isn't a colour, a link that isn't https or a part
 * in the wrong shape is left out and the built-in look is used for it, so nothing set on the server
 * can stop the app from opening. {} is the built-in look.
 */
data class AppDesign(
    val villages: Map<String, VillageColours> = emptyMap(),
    val day: Long? = null,
    val night: Long? = null,
    val greeting: Greeting? = null,
    val picture: HomePicture? = null,
    val words: Map<String, String> = emptyMap(),
    /** What Home shows above the posts, in order. Posts always follow and can't be hidden. */
    val home: List<String> = HOME,
) {
    companion object {
        val HOME = listOf("greeting", "weather", "prayer", "picture", "notice", "birthdays", "news")
        private val WORDS = mapOf("home_title" to 24, "island_title" to 14, "island_text" to 70, "market_title" to 14, "market_text" to 70)
        private val MOTIFS = setOf("moon", "stars", "flag", "plain")

        fun read(json: JsonObject): AppDesign {
            val app = json["app"] as? JsonObject
            val home = json["home"] as? JsonObject
            val order = home?.get("order").names().filter { it in HOME }.distinct()
            val hidden = home?.get("hidden").names().toSet()
            return AppDesign(
                villages = (json["villages"] as? JsonObject).orEmpty().mapNotNull { (name, v) ->
                    val o = v as? JsonObject ?: return@mapNotNull null
                    if (name !in Villages.all) return@mapNotNull null
                    val first = o["primary"].colour() ?: return@mapNotNull null
                    val second = o["secondary"].colour() ?: return@mapNotNull null
                    name to VillageColours(first, second, o["tertiary"].colour() ?: first, o["symbol"].colour()?.takeIf { it != first })
                }.toMap(),
                day = app?.get("day").colour(),
                night = app?.get("night").colour(),
                greeting = (json["greeting"] as? JsonObject)?.let { g ->
                    val text = g["text"].text(90) ?: return@let null
                    // A date nobody can read means "don't know when", and a greeting must never stay up for ever by mistake.
                    if (g["from"].badDate() || g["until"].badDate()) return@let null
                    Greeting(text, g["colour"].colour() ?: 0xFF0B6E8C, g["motif"].text(10)?.takeIf { it in MOTIFS } ?: "plain", g["from"].date(), g["until"].date())
                },
                picture = (json["picture"] as? JsonObject)?.let { p ->
                    val url = p["url"].link() ?: return@let null
                    if (p["until"].badDate()) return@let null
                    HomePicture(url, p["title"].text(50), p["text"].text(120), p["link"].link(), p["until"].date())
                },
                words = (json["words"] as? JsonObject).orEmpty().mapNotNull { (k, v) -> WORDS[k]?.let { max -> v.text(max) }?.let { k to it } }.toMap(),
                // Anything the server doesn't mention keeps its built-in place at the end, so a new app's new parts still show.
                home = (order + HOME.filter { it !in order }).filter { it !in hidden },
            )
        }

        private fun JsonElement?.string(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
        private fun JsonElement?.names(): List<String> = (this as? JsonArray)?.mapNotNull { it.string() }.orEmpty()
        private fun JsonElement?.text(max: Int): String? = string()?.trim()?.takeIf { it.isNotEmpty() }?.take(max)
        private fun JsonElement?.link(): String? = string()?.trim()?.takeIf { it.startsWith("https://") && it.length in 12..500 && ' ' !in it }
        private fun JsonElement?.date(): LocalDate? = string()?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        private fun JsonElement?.badDate(): Boolean = !string().isNullOrBlank() && date() == null
        private fun JsonElement?.colour(): Long? = string()?.takeIf { Regex("#[0-9A-Fa-f]{6}").matches(it) }?.let { 0xFF000000L or it.drop(1).toLong(16) }
    }
}
