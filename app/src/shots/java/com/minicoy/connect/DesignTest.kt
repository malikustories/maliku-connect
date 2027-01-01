package com.minicoy.connect

import com.minicoy.connect.data.AppDesign
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the app makes of the design settings, whatever the server sends. */
class DesignTest {
    private fun read(s: String) = AppDesign.read(Json.parseToJsonElement(s) as JsonObject)

    @Test fun nothingSetIsTheBuiltInLook() = assertEquals(AppDesign(), read("{}"))

    @Test fun everythingSet() {
        val d = read("""{"villages":{"Bada":{"primary":"#112233","secondary":"#FFFFFF","tertiary":"#445566","symbol":"#FF0000"}},"app":{"day":"#0B6E8C","night":"#ffcc00"},
            "greeting":{"text":" Eid Mubarak ","colour":"#0E6B4F","motif":"moon","from":"2027-03-09","until":"2027-03-12"},
            "picture":{"url":"https://example.com/a.jpg","title":"Boat race","link":"https://example.com"},"words":{"home_title":"Eid in Maliku"},"home":{"order":["news","weather"],"hidden":["prayer"]}}""")
        assertEquals(0xFF112233, d.villages.getValue("Bada").primary); assertEquals(0xFFFF0000, d.villages.getValue("Bada").symbol)
        assertEquals(0xFFFFCC00, d.night); assertEquals("Eid Mubarak", d.greeting!!.text); assertEquals("Eid in Maliku", d.words["home_title"])
        assertEquals(listOf("news", "weather", "greeting", "picture", "notice", "birthdays"), d.home)
        fun on(day: String) = d.greeting!!.shownOn(LocalDate.parse(day))
        assertTrue(!on("2027-03-08") && on("2027-03-09") && on("2027-03-12") && !on("2027-03-13"))
    }

    @Test fun wrongValuesAreLeftOutOneByOne() {
        val d = read("""{"villages":{"Atlantis":{"primary":"#112233","secondary":"#FFFFFF"},"Bada":{"primary":"red","secondary":"#FFFFFF"},"Aloodi":7},"app":{"day":"blue","night":"#00FF00"},
            "greeting":{"text":"Hi","until":"soon"},"picture":{"url":"http://example.com/a.jpg"},"words":{"home_title":"${"x".repeat(200)}","other":"y","market_title":5},"home":{"order":["news","news","bogus",3],"hidden":"news"}}""")
        assertTrue(d.villages.isEmpty()); assertNull(d.day); assertEquals(0xFF00FF00, d.night); assertNull(d.greeting); assertNull(d.picture)
        assertEquals(24, d.words.getValue("home_title").length); assertEquals(1, d.words.size); assertEquals(AppDesign.HOME.size, d.home.size); assertEquals("news", d.home.first())
    }

    @Test fun wrongShapesNeverCrash() = listOf("villages", "app", "greeting", "picture", "words", "home").forEach { k ->
        listOf("null", "3", "\"x\"", "[]", "[1,{}]", "{\"order\":{},\"url\":[],\"text\":{},\"day\":[]}").forEach { v -> assertEquals("$k=$v", AppDesign.HOME, read("{\"$k\":$v}").home) }
    }
}
