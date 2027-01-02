package com.minicoy.connect.data

import com.minicoy.connect.data.model.Business
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

@Serializable
data class BusinessName(val id: String, val name: String, val village: String? = null)

/** Something in a text that opens when it is tapped. */
sealed interface TapTarget {
    data class Web(val url: String) : TapTarget
    data class Shop(val id: String) : TapTarget
    data class Person(val username: String) : TapTarget
}

data class TapSpot(val start: Int, val end: Int, val target: TapTarget)

object TapTargets {
    private val WEB = Regex("""(?:https?://|www\.)[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val USERNAME = Regex("""[a-z0-9][a-z0-9._]{1,18}[a-z0-9]""", RegexOption.IGNORE_CASE)

    /** Web links, "@Business name" and "@username" in [text]. A business wins over a username, and the longest name wins. */
    fun find(text: String, shops: List<BusinessName>): List<TapSpot> {
        if ('@' !in text && "www." !in text.lowercase() && "://" !in text) return emptyList()
        val out = mutableListOf<TapSpot>()
        WEB.findAll(text).forEach { m ->
            if (m.range.first > 0 && text[m.range.first - 1].let { it.isLetterOrDigit() || it == '@' }) return@forEach
            var url = m.value.trimEnd('.', ',', ';', ':', '!', '?', '\'', '…', '*', '_')
            // "(see www.example.com)" leaves the bracket out, "…/Name_(boat)" keeps its own.
            while (url.endsWith(')') && url.count { it == ')' } > url.count { it == '(' }) url = url.dropLast(1)
            val address = if (url.startsWith("www.", true)) "https://$url" else url
            if (address.substringAfter("://").substringBefore('/').let { '.' in it && it.length > 3 }) out += TapSpot(m.range.first, m.range.first + url.length, TapTarget.Web(address))
        }
        val byLength = shops.sortedByDescending { it.name.length }
        var i = text.indexOf('@')
        while (i >= 0) {
            val at = i; i = text.indexOf('@', at + 1)
            if (out.any { at in it.start until it.end } || (at > 0 && text[at - 1].isLetterOrDigit())) continue
            val shop = byLength.firstOrNull { s ->
                val end = at + 1 + s.name.length
                s.name.length >= 2 && text.regionMatches(at + 1, s.name, 0, s.name.length, ignoreCase = true) && (end >= text.length || !text[end].isLetterOrDigit())
            }
            if (shop != null) { out += TapSpot(at, at + 1 + shop.name.length, TapTarget.Shop(shop.id)); continue }
            val person = USERNAME.matchAt(text, at + 1) ?: continue
            if (person.range.last + 1 < text.length && text[person.range.last + 1].isLetterOrDigit()) continue
            out += TapSpot(at, person.range.last + 1, TapTarget.Person(person.value.lowercase()))
        }
        return out.sortedBy { it.start }
    }

    /** What is being typed after an "@" just before [cursor], or null when no mention is being typed. */
    fun typing(text: String, cursor: Int): String? {
        val at = text.lastIndexOf('@', (cursor - 1).coerceAtLeast(0)).takeIf { it in 0 until cursor } ?: return null
        if (at > 0 && !text[at - 1].isWhitespace() && text[at - 1] !in "([\"'") return null
        return text.substring(at + 1, cursor).takeIf { it.length <= 40 && '\n' !in it && '@' !in it }
    }

    fun suggest(typed: String, shops: List<BusinessName>): List<BusinessName> {
        val q = typed.trimStart()
        if (shops.any { it.name.equals(q.trimEnd(), true) } && q.endsWith(' ')) return emptyList()
        return shops.filter { it.name.contains(q, true) }.sortedWith(compareBy({ !it.name.startsWith(q, true) }, { it.name.lowercase() })).take(10)
    }
}

/** The live businesses' names, kept on the phone, so mentions work in every text without asking the server each time. */
class BusinessNames(private val repo: MarketRepository, private val cache: OfflineCache) {
    private val _all = MutableStateFlow(cache.read<List<BusinessName>>("business-names") ?: cache.read<List<Business>>("businesses").orEmpty().filter { it.status == "approved" }.map { BusinessName(it.id, it.name, it.village) })
    val all: StateFlow<List<BusinessName>> = _all.asStateFlow()

    suspend fun refresh() {
        runCatching { repo.businessNames() }.onSuccess { _all.value = it; cache.write("business-names", it) }
    }
}
