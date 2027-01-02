package com.minicoy.connect

import com.minicoy.connect.data.BusinessName
import com.minicoy.connect.data.TapTarget
import com.minicoy.connect.data.TapTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What opens when tapped in a text, and what stays plain. */
class TapTargetsTest {
    private val shops = listOf(BusinessName("1", "beadscharms"), BusinessName("2", "Island Cafe"), BusinessName("3", "Island Cafe Two"), BusinessName("4", "A&B Store (Bada)"))
    private fun found(t: String) = TapTargets.find(t, shops).map { t.substring(it.start, it.end) to it.target }
    private fun web(u: String) = TapTarget.Web(u)

    @Test fun links() {
        assertEquals(listOf("https://malikustories.github.io/maliku-connect/" to web("https://malikustories.github.io/maliku-connect/")), found("Get it: https://malikustories.github.io/maliku-connect/, now"))
        assertEquals(listOf("www.example.com/a_(b)" to web("https://www.example.com/a_(b)")), found("(see www.example.com/a_(b))."))
        assertEquals(listOf("HTTP://Example.com?x=1&y=2" to web("HTTP://Example.com?x=1&y=2")), found("HTTP://Example.com?x=1&y=2!"))
        listOf("no link here. Really", "4.30pm", "https://", "www.", "a://b", "javascript:alert(1)", "file:///sdcard/x", "mail me@example.com").forEach { assertEquals(it, emptyList<Any>(), found(it)) }
    }

    @Test fun businesses() {
        assertEquals(listOf("@beadscharms" to TapTarget.Shop("1")), found("New at @beadscharms!"))
        assertEquals(listOf("@BeadsCharms" to TapTarget.Shop("1")), found("@BeadsCharms"))
        assertEquals(listOf("@Island Cafe Two" to TapTarget.Shop("3")), found("Lunch at @Island Cafe Two today"))
        assertEquals(listOf("@Island Cafe" to TapTarget.Shop("2")), found("Lunch at @Island Cafe today"))
        assertEquals(listOf("@A&B Store (Bada)" to TapTarget.Shop("4"), "@beadscharms" to TapTarget.Shop("1")), found("@A&B Store (Bada), @beadscharms"))
    }

    @Test fun people() {
        assertEquals(listOf("@sample.one" to TapTarget.Person("sample.one")), found("Thanks @sample.one."))
        assertEquals(listOf("@beadscharmsx" to TapTarget.Person("beadscharmsx")), found("@beadscharmsx"))
        listOf("@", "@ hello", "a@beadscharms", "@ab", "@@", "https://x.com/@beadscharms".substring(0, 0)).forEach { assertEquals(it, emptyList<Any>(), found(it)) }
        assertEquals(1, found("https://example.com/@beadscharms").size)
    }

    @Test fun typing() {
        assertEquals("", TapTargets.typing("Hi @", 4)); assertEquals("isl", TapTargets.typing("Hi @isl and", 7)); assertEquals("island c", TapTargets.typing("@island c", 9))
        assertNull(TapTargets.typing("me@isl", 6)); assertNull(TapTargets.typing("@isl\nnew", 8)); assertNull(TapTargets.typing("", 0)); assertNull(TapTargets.typing("hello", 3))
        assertEquals(listOf("2", "3"), TapTargets.suggest("isl", shops).map { it.id }); assertEquals(4, TapTargets.suggest("", shops).size)
        assertEquals(emptyList<Any>(), TapTargets.suggest("beadscharms ", shops)); assertEquals(emptyList<Any>(), TapTargets.suggest("zzz", shops))
    }

    @Test fun strangeTextNeverCrashes() = listOf("@", "@@@@", "https://https://", "((((www.a.b))))", "\uD83C\uDF34@\uD83C\uDF34", "@".repeat(500), "www." + "a".repeat(5000)).forEach { t ->
        TapTargets.find(t, shops); for (c in 0..minOf(t.length, 20)) TapTargets.typing(t, c)
    }
}
