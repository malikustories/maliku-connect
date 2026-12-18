package com.minicoy.connect.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

enum class Prayer(val label: String) { Fajr("Fajr"), Sunrise("Sunrise"), Dhuhr("Dhuhr"), Asr("Asr"), Maghrib("Maghrib"), Isha("Isha") }

/** Standard calculation methods: Fajr and Isha sun angles (Isha may be a fixed interval after Maghrib). */
enum class PrayerMethod(val label: String, val fajr: Double, val isha: Double, val ishaMinutes: Int = 0) {
    Karachi("University of Islamic Sciences, Karachi", 18.0, 18.0),
    MWL("Muslim World League", 18.0, 17.0),
    ISNA("Islamic Society of North America", 15.0, 15.0),
    Egypt("Egyptian General Authority", 19.5, 17.5),
    Makkah("Umm al-Qura, Makkah", 18.5, 0.0, ishaMinutes = 90),
}

/** Asr shadow length: Shafi'i, Maliki and Hanbali use 1, Hanafi uses 2. */
enum class AsrRule(val label: String, val factor: Int) { Standard("Shafi'i (standard)", 1), Hanafi("Hanafi", 2) }

/**
 * Daily prayer times for Minicoy, worked out on the phone with the well-known PrayTimes
 * astronomical formulas (no internet needed). Minicoy: 8.283° N, 73.050° E, IST (UTC+5:30).
 * Mosques may round or add a few minutes; the per-prayer adjustments cover that.
 */
object PrayerCalculator {
    const val LATITUDE = 8.2833
    const val LONGITUDE = 73.0500
    val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    private const val TZ_HOURS = 5.5

    fun timesFor(date: LocalDate, method: PrayerMethod, asr: AsrRule, adjust: Map<Prayer, Int> = emptyMap()): Map<Prayer, LocalTime> {
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - LONGITUDE / (15.0 * 24.0)
        // Two passes refine the times using the sun position at each time (standard PrayTimes approach).
        var t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0, 18.0)
        repeat(2) { t = compute(jd, t, method, asr) }
        val dhuhr = t[2] + TZ_HOURS - LONGITUDE / 15.0
        val out = linkedMapOf<Prayer, Double>()
        out[Prayer.Fajr] = t[0] + TZ_HOURS - LONGITUDE / 15.0
        out[Prayer.Sunrise] = t[1] + TZ_HOURS - LONGITUDE / 15.0
        out[Prayer.Dhuhr] = dhuhr + 1.0 / 60.0          // a minute after the sun passes the meridian
        out[Prayer.Asr] = t[3] + TZ_HOURS - LONGITUDE / 15.0
        out[Prayer.Maghrib] = t[4] + TZ_HOURS - LONGITUDE / 15.0
        out[Prayer.Isha] = if (method.ishaMinutes > 0) out[Prayer.Maghrib]!! + method.ishaMinutes / 60.0 else t[6] + TZ_HOURS - LONGITUDE / 15.0
        return out.mapValues { (p, h) -> toTime(h + (adjust[p] ?: 0) / 60.0) }
    }

    private fun compute(jd: Double, t: DoubleArray, m: PrayerMethod, asr: AsrRule): DoubleArray {
        val fajr = sunAngleTime(jd, m.fajr, t[0] / 24.0, ccw = true)
        val sunrise = sunAngleTime(jd, 0.833, t[1] / 24.0, ccw = true)
        val dhuhr = midDay(jd, t[2] / 24.0)
        val asrT = asrTime(jd, asr.factor, t[3] / 24.0)
        val sunset = sunAngleTime(jd, 0.833, t[4] / 24.0, ccw = false)
        val isha = sunAngleTime(jd, if (m.isha > 0) m.isha else 18.0, t[6] / 24.0, ccw = false)
        return doubleArrayOf(fajr, sunrise, dhuhr, asrT, sunset, sunset, isha)
    }

    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0; var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    /** Returns (declination°, equation of time in hours). */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * d, 360.0)
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g), 360.0)
        val e = 23.439 - 0.00000036 * d
        val ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0
        val eqt = q / 15.0 - fix(ra, 24.0)
        val decl = darcsin(dsin(e) * dsin(l))
        return decl to eqt
    }

    private fun midDay(jd: Double, t: Double): Double = fix(12 - sunPosition(jd + t).second, 24.0)

    private fun sunAngleTime(jd: Double, angle: Double, t: Double, ccw: Boolean): Double {
        val decl = sunPosition(jd + t).first
        val noon = midDay(jd, t)
        val x = (-dsin(angle) - dsin(decl) * dsin(LATITUDE)) / (dcos(decl) * dcos(LATITUDE))
        val h = darccos(x.coerceIn(-1.0, 1.0)) / 15.0
        return noon + if (ccw) -h else h
    }

    private fun asrTime(jd: Double, factor: Int, t: Double): Double {
        val decl = sunPosition(jd + t).first
        val angle = -darccot(factor + dtan(abs(LATITUDE - decl)))
        return sunAngleTime(jd, angle, t, ccw = false)
    }

    private fun toTime(hours: Double): LocalTime {
        val total = (fix(hours, 24.0) * 60).roundToInt() % (24 * 60)
        return LocalTime.of(total / 60, total % 60)
    }

    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }
    private fun dsin(d: Double) = sin(Math.toRadians(d))
    private fun dcos(d: Double) = cos(Math.toRadians(d))
    private fun dtan(d: Double) = tan(Math.toRadians(d))
    private fun darcsin(x: Double) = Math.toDegrees(asin(x))
    private fun darccos(x: Double) = Math.toDegrees(acos(x))
    private fun darctan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun darccot(x: Double) = Math.toDegrees(atan(1 / x))
}

/** Prayer settings and reminders, kept on this phone only. */
class PrayerSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("prayer", Context.MODE_PRIVATE)

    data class Settings(
        val method: PrayerMethod = PrayerMethod.Karachi,
        val asr: AsrRule = AsrRule.Standard,
        val adjust: Map<Prayer, Int> = emptyMap(),
        val reminders: Set<Prayer> = emptySet(),
        val minutesBefore: Int = 0,
        /** Shift the Hijri date to match the local moon sighting (−2…+2 days). */
        val hijriAdjust: Int = 0,
    )

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun read() = Settings(
        method = runCatching { PrayerMethod.valueOf(prefs.getString("method", null)!!) }.getOrDefault(PrayerMethod.Karachi),
        asr = runCatching { AsrRule.valueOf(prefs.getString("asr", null)!!) }.getOrDefault(AsrRule.Standard),
        adjust = Prayer.entries.associateWith { prefs.getInt("adj_${it.name}", 0) }.filterValues { it != 0 },
        reminders = prefs.getStringSet("reminders", emptySet())!!.mapNotNull { runCatching { Prayer.valueOf(it) }.getOrNull() }.toSet(),
        minutesBefore = prefs.getInt("before", 0),
        hijriAdjust = prefs.getInt("hijri_adj", 0),
    )

    fun update(block: (Settings) -> Settings) {
        val s = block(_settings.value)
        prefs.edit().apply {
            putString("method", s.method.name); putString("asr", s.asr.name)
            Prayer.entries.forEach { putInt("adj_${it.name}", s.adjust[it] ?: 0) }
            putStringSet("reminders", s.reminders.map { it.name }.toSet())
            putInt("before", s.minutesBefore)
            putInt("hijri_adj", s.hijriAdjust)
        }.apply()
        _settings.value = s
    }

    fun times(date: LocalDate): Map<Prayer, LocalTime> = _settings.value.let { PrayerCalculator.timesFor(date, it.method, it.asr, it.adjust) }

    /** The next prayer (Sunrise excluded) from [now], today or tomorrow. */
    fun next(now: LocalDateTime = LocalDateTime.now(PrayerCalculator.ZONE)): Pair<Prayer, LocalDateTime> {
        for (day in 0..1) {
            val date = now.toLocalDate().plusDays(day.toLong())
            times(date).filterKeys { it != Prayer.Sunrise }.forEach { (p, t) ->
                val at = date.atTime(t)
                if (at.isAfter(now)) return p to at
            }
        }
        val d = now.toLocalDate().plusDays(1)
        return Prayer.Fajr to d.atTime(times(d)[Prayer.Fajr]!!)
    }
}
