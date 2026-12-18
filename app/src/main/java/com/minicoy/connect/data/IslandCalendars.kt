package com.minicoy.connect.data

import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import java.time.LocalDate
import java.time.MonthDay

/** One Nakaiy period: from/to (month-day, inclusive), name and what the season is like. */
data class Nakaiy(val from: MonthDay, val to: MonthDay, val name: String, val characteristics: String) {
    fun contains(d: MonthDay): Boolean =
        if (from <= to) d >= from && d <= to else d >= from || d <= to   // Mula/Furahalha cross the new year
}

/**
 * The traditional Nakaiy calendar of 27 periods used for fishing and farming, as given by the
 * community (table supplied by the user, Dec 2026). Dates are the same every year.
 */
object NakaiyCalendar {
    private fun md(m: Int, d: Int) = MonthDay.of(m, d)

    val all: List<Nakaiy> = listOf(
        Nakaiy(md(12, 10), md(12, 22), "Mula", "Strong winds, rough seas, good fishing in the north"),
        Nakaiy(md(12, 23), md(1, 5), "Furahalha", "Strong NE winds, rough seas, good northern fishing"),
        Nakaiy(md(1, 6), md(1, 18), "Uthurahalha", "Clear skies, strong winds, rough seas"),
        Nakaiy(md(1, 19), md(1, 31), "Huvan", "Calm seas, blue skies, good fishing in the east"),
        Nakaiy(md(2, 1), md(2, 13), "Dhinasha", "NE winds, moderate seas, sunshine"),
        Nakaiy(md(2, 14), md(2, 26), "Hiyaviha", "Calm seas, hot days and nights"),
        Nakaiy(md(2, 27), md(3, 11), "Furabadhuruva", "Thunderstorms; plants cut, dried, and burnt"),
        Nakaiy(md(3, 12), md(3, 25), "Fasbadhuruva", "Clear skies; thunder means good yam harvest"),
        Nakaiy(md(3, 26), md(4, 7), "Reyva", "Severe storms possible, good northern fishing"),
        Nakaiy(md(4, 8), md(4, 21), "Assidha", "Begins stormy, then hot and dry; millet and trees planted"),
        Nakaiy(md(4, 22), md(5, 5), "Burunu", "Starts stormy, then calm; fields cleared, seeds sown"),
        Nakaiy(md(5, 6), md(5, 19), "Kethi", "Dark clouds, frequent rains, sowing continues"),
        Nakaiy(md(5, 20), md(6, 2), "Roanu", "Storms, strong winds, rough seas"),
        Nakaiy(md(6, 3), md(6, 16), "Miyahelia", "Rough seas, strong westerly winds, fields weeded"),
        Nakaiy(md(6, 17), md(6, 30), "Adha", "SW winds, light rain, schools of fish, transplanting"),
        Nakaiy(md(7, 1), md(7, 14), "Funoas", "Rough seas, sudden gales, transplanting continues"),
        Nakaiy(md(7, 15), md(7, 28), "Fus", "Wet, overcast, good fishing"),
        Nakaiy(md(7, 29), md(8, 10), "Ahuliha", "Fewer storms, calmer, grain harvest"),
        Nakaiy(md(8, 11), md(8, 23), "Maa", "Generally calm, harvesting continues"),
        Nakaiy(md(8, 24), md(9, 6), "Fura", "Isolated showers, mostly dry, harvesting continues"),
        Nakaiy(md(9, 7), md(9, 20), "Uthura", "Strong NW winds, isolated showers"),
        Nakaiy(md(9, 21), md(10, 3), "Atha", "Clear, calm, isolated showers"),
        Nakaiy(md(10, 4), md(10, 17), "Hitha", "Light winds, isolated showers"),
        Nakaiy(md(10, 18), md(10, 30), "Hey", "Strong winds all directions, excellent tuna fishing"),
        Nakaiy(md(11, 1), md(11, 13), "Viha", "Calm days, good fishing"),
        Nakaiy(md(11, 14), md(11, 26), "Nora", "Light winds, sun showers, unsettled sea currents"),
        Nakaiy(md(11, 27), md(12, 9), "Dosha", "Light NE winds, good fishing"),
    )

    /** The Nakaiy for a date. A day the table skips (31 Oct) belongs to the period before it. */
    fun on(date: LocalDate): Nakaiy {
        val d = MonthDay.from(date)
        all.firstOrNull { it.contains(d) }?.let { return it }
        return on(date.minusDays(1))
    }

    /** First and last day of the Nakaiy that contains [date], as real dates. */
    fun span(date: LocalDate): Pair<LocalDate, LocalDate> {
        val n = on(date)
        var start = date
        while (on(start.minusDays(1)) == n) start = start.minusDays(1)
        var end = date
        while (on(end.plusDays(1)) == n) end = end.plusDays(1)
        return start to end
    }

    fun next(date: LocalDate): Pair<Nakaiy, LocalDate> {
        val end = span(date).second
        return on(end.plusDays(1)) to end.plusDays(1)
    }
}

/** A Hijri date (Umm al-Qura), with a ±2-day adjustment for local moon sighting. */
data class HijriDate(val day: Int, val month: Int, val year: Int) {
    val monthName: String get() = HijriCalendar.months[month]
    override fun toString() = "$day $monthName $year AH"
}

object HijriCalendar {
    val months = listOf(
        "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qa'dah", "Dhu al-Hijjah",
    )

    fun of(date: LocalDate, adjustDays: Int = 0): HijriDate {
        val cal = IslamicCalendar(TimeZone.getTimeZone("Asia/Kolkata"))
        cal.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        val d = date.plusDays(adjustDays.toLong())
        cal.clear()
        cal.timeInMillis = d.atTime(12, 0).atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()
        return HijriDate(cal.get(IslamicCalendar.DAY_OF_MONTH), cal.get(IslamicCalendar.MONTH), cal.get(IslamicCalendar.YEAR))
    }

    /** Every Gregorian date in the Hijri month that contains [date]. */
    fun monthDays(date: LocalDate, adjustDays: Int = 0): List<Pair<LocalDate, HijriDate>> {
        val h = of(date, adjustDays)
        var start = date
        while (of(start.minusDays(1), adjustDays).month == h.month) start = start.minusDays(1)
        val out = mutableListOf<Pair<LocalDate, HijriDate>>()
        var d = start
        while (true) {
            val hd = of(d, adjustDays)
            if (hd.month != h.month) break
            out += d to hd
            d = d.plusDays(1)
        }
        return out
    }

    /** Well-known days, so the calendar can mark them. */
    fun occasion(h: HijriDate): String? = when {
        h.month == 0 && h.day == 1 -> "Islamic New Year"
        h.month == 0 && h.day == 10 -> "Ashura"
        h.month == 2 && h.day == 12 -> "Mawlid"
        h.month == 6 && h.day == 27 -> "Isra and Mi'raj"
        h.month == 7 && h.day == 15 -> "Mid-Sha'ban"
        h.month == 8 && h.day == 1 -> "Ramadan begins"
        h.month == 8 && h.day == 27 -> "Laylat al-Qadr (27th night)"
        h.month == 9 && h.day == 1 -> "Eid al-Fitr"
        h.month == 11 && h.day == 9 -> "Day of Arafah"
        h.month == 11 && h.day == 10 -> "Eid al-Adha"
        else -> null
    }
}
