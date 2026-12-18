package com.minicoy.connect.ui.news

import com.minicoy.connect.ui.theme.adaptive
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import com.minicoy.connect.ui.motion.IconMotion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Colour-coded categories: soft tinted backgrounds with one strong hue each. */
enum class NewsCategory(val key: String, val label: String, val icon: ImageVector, val color: Color, val motion: IconMotion) {
    News("news", "News", Icons.Rounded.Campaign, Color(0xFF0B7F8A), IconMotion.Megaphone),
    Event("event", "Events", Icons.Rounded.Celebration, Color(0xFFB86E12), IconMotion.Confetti),
    Transport("transport", "Ship & helicopter", Icons.Rounded.DirectionsBoat, Color(0xFF2F5D8A), IconMotion.Rock),
    Utility("utility", "Power & water", Icons.Rounded.Bolt, Color(0xFFB5452F), IconMotion.Flicker);

    companion object {
        fun of(key: String): NewsCategory = entries.firstOrNull { it.key == key } ?: News
    }
}

/** Parses a Postgres timestamptz into the phone's time zone. */
fun parseLocal(timestamp: String?): ZonedDateTime? = timestamp?.let {
    runCatching { OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()
}

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun ZonedDateTime.dayLabel(): String = format(dayFormat)
fun ZonedDateTime.timeLabel(): String = format(timeFormat)
fun ZonedDateTime.monthShort(): String = format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)).uppercase()

/** The category colour tuned for the current theme (lifted on the Night Lagoon). */
val NewsCategory.tone: Color
    @Composable @ReadOnlyComposable get() = color.adaptive()
