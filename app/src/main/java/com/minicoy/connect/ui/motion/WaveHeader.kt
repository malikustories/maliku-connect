package com.minicoy.connect.ui.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.theme.LocalDarkTheme
import com.minicoy.connect.ui.theme.LocalVillageTheme
import com.minicoy.connect.ui.theme.OceanNavy
import com.minicoy.connect.ui.theme.SunGold
import com.minicoy.connect.ui.theme.VillageBackdrop
import com.minicoy.connect.ui.three.IslandStage
import com.minicoy.connect.ui.three.Thing
import com.minicoy.connect.ui.three.ThingStage
import com.minicoy.connect.ui.three.rememberSpin
import com.minicoy.connect.ui.three.spinnable
import kotlin.math.floor
import kotlin.math.sin

/**
 * The big card at the top of a tab: the village's colours (or the lagoon's), pixel surf along its
 * foot, a title that bounces in, and a 3D object standing out over the edge that can be spun.
 * With no [thing] it holds the whole island.
 */
@Composable
fun WaveHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    thing: Thing? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val village = LocalVillageTheme.current
    val dark = LocalDarkTheme.current
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(34.dp)
    val ink = village?.onGradient ?: Color.White
    val cardHeight = if (thing == null) 190.dp else 158.dp
    val glow = village?.primary ?: primary
    val time = rememberIdleTime()
    Box(modifier.padding(horizontal = 16.dp).fillMaxWidth().cardIn()) {
        val card = Modifier.padding(top = 22.dp).fillMaxWidth().height(cardHeight)
            .shadow(20.dp, shape, ambientColor = glow.copy(alpha = 0.45f), spotColor = glow.copy(alpha = 0.55f)).clip(shape)
        if (village != null) VillageBackdrop(village, card, emblemSize = 128.dp, minis = false, emblemAt = BiasAlignment(0.10f, 0.1f), emblemAlpha = 0.17f) { Box(Modifier.matchParentSize().drawBehind { drawPixelSurf(time.value, Color.White) }) }
        else Box(card.drawBehind {
            drawRect(Brush.linearGradient(listOf(if (dark) Color(0xFF0A3A52) else Color(0xFF0B6E8C), if (dark) Color(0xFF0B5A66) else lerp(primary, Color(0xFF35C6C9), 0.55f)), Offset.Zero, Offset(size.width, size.height)))
            drawCircle(Brush.radialGradient(listOf(SunGold.copy(alpha = if (dark) 0.18f else 0.55f), Color.Transparent), Offset(size.width * 0.86f, 0f), size.width * 0.5f), size.width * 0.5f, Offset(size.width * 0.86f, 0f))
            drawPixelSurf(time.value, Color.White)
        })
        // The object is taller than the card and breaks out of its top edge, without taking room itself.
        Box(Modifier.matchParentSize().wrapContentSize(Alignment.TopEnd, unbounded = true)) { if (thing != null) ThingStage(thing, (village?.primary ?: Color(0xFFEE6A4D)).toArgb(), Modifier.offset(x = 4.dp, y = (-8).dp).size(176.dp))
        else {
            val spin = rememberSpin(yaw = 0.5f, rest = 0.40f)
            // Village cards are bright in both themes, so the island in them stays in daylight.
            IslandStage(spin, if (dark && village == null) 0f else 1f, Modifier.offset(x = 30.dp, y = (-10).dp).size(236.dp).spinnable(spin), boatColor = (village?.primary ?: Color(0xFFEE6A4D)).toArgb(), distance = 96f, lookY = 3.8f)
        } }
        Column(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = if (village != null) 36.dp else 44.dp).fillMaxWidth(if (thing == null) 0.42f else 0.54f)) {
            if (village != null) Text(village.village, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.82f), modifier = Modifier.riseIn(200))
            KineticText(title, MaterialTheme.typography.displaySmall, ink, startDelay = 120)
            if (subtitle != null) RiseText(subtitle, MaterialTheme.typography.bodySmall, ink.copy(alpha = 0.86f), delayMillis = 260, maxLines = 3)
        }
        if (trailing != null) Box(Modifier.align(Alignment.TopEnd).padding(top = 30.dp, end = 8.dp)) { trailing() }
    }
}

/** Pixel waves along the bottom edge: the same squares as the sea under the pages, three rollers deep. */
internal fun DrawScope.drawPixelSurf(t: Float, color: Color) {
    val px = 3.dp.toPx()
    val cols = (size.width / px).toInt() + 1
    for (layer in 0..2) {
        // The front rollers stand clear of the ones behind, so their crests never cross.
        val base = 13f - layer * 4.4f
        val dir = if (layer == 1) -1f else 1f
        fun rows(x: Int) = floor(base + sin(x * (0.075f + layer * 0.022f) + t * (0.9f + layer * 0.3f) * dir) * 1.5f + sin(x * 0.19f - t * 0.7f + layer * 2f) * 0.6f).coerceAtLeast(0f)
        var x = 0
        while (x < cols) {
            val h = rows(x)
            // Neighbours at the same height are drawn as one block.
            var n = 1
            while (x + n < cols && rows(x + n) == h) n++
            val top = size.height - h * px
            drawRect(color.copy(alpha = 0.15f), Offset(x * px, top), Size(n * px, h * px))
            drawRect(color.copy(alpha = 0.34f + 0.20f * layer), Offset(x * px, top), Size(n * px, px))
            x += n
        }
    }
}
