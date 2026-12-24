package com.minicoy.connect.ui.sea

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.minicoy.connect.ui.theme.LocalDarkTheme
import com.minicoy.connect.ui.theme.LocalVillageTheme
import com.minicoy.connect.ui.theme.SunGold

/** Calm lagoon water, from the horizon down to the shallows. */
internal fun lagoonWater(night: Boolean): List<Color> =
    if (night) listOf(Color(0xFF06263B), Color(0xFF08354F), Color(0xFF0B4D69), Color(0xFF0F6A86))
    else listOf(Color(0xFF25A7BC), Color(0xFF3CC0C9), Color(0xFF67D8D1), Color(0xFFA6EBE0))

/**
 * Page background for every screen: sand warmed by the sky. It covers whatever is behind it, so
 * screens can slide over each other.
 */
fun Modifier.islandPage(): Modifier = composed {
    val page = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary
    val dark = LocalDarkTheme.current
    val village = LocalVillageTheme.current
    drawBehind {
        drawRect(page)
        // Morning light from the top corner; at night, a trace of moonlit lagoon.
        val glow = if (dark) lerp(accent, Color(0xFF2B5EA8), 0.72f).copy(alpha = 0.20f) else (village?.primary ?: SunGold).copy(alpha = if (village == null) 0.17f else 0.10f)
        drawRect(Brush.radialGradient(listOf(glow, Color.Transparent), Offset(size.width * 0.92f, -size.width * 0.05f), size.width * 0.95f), size = Size(size.width, minOf(size.height, size.width)))
    }
}
