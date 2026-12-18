package com.minicoy.connect.ui.components

import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Parses Postgres timestamps from both the REST API ("2026-12-17T10:00:00.12+00:00")
 * and Realtime, which can send "2026-12-17 10:00:00.12+00" or no offset at all (UTC).
 */
fun parseTimestamp(raw: String?): OffsetDateTime? {
    if (raw.isNullOrBlank()) return null
    var t = raw.trim().replace(' ', 'T')
    if (Regex("[+-]\\d{2}$").containsMatchIn(t)) t += ":00"
    if (t.endsWith("Z").not() && !Regex("[+-]\\d{2}:\\d{2}$").containsMatchIn(t)) t += "Z"
    return runCatching { OffsetDateTime.parse(t) }.getOrNull()
}

/** "now", "5m", "3h", "2d", then "12 Dec" / "12 Dec 2025". */
fun timeAgo(timestamp: String, now: OffsetDateTime = OffsetDateTime.now()): String {
    val time = parseTimestamp(timestamp) ?: return ""
    val d = Duration.between(time, now)
    return when {
        d.toMinutes() < 1 -> "now"
        d.toMinutes() < 60 -> "${d.toMinutes()}m"
        d.toHours() < 24 -> "${d.toHours()}h"
        d.toDays() < 7 -> "${d.toDays()}d"
        else -> {
            val local = time.atZoneSameInstant(ZoneId.systemDefault())
            val pattern = if (local.year == now.year) "d MMM" else "d MMM yyyy"
            local.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
        }
    }
}
