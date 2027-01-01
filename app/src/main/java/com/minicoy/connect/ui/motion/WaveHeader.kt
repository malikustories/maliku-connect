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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

/**
 * The big card at the top of a tab: the village's colours (or the lagoon's), a title that bounces
 * in, and a 3D object standing out over the edge that can be spun. With no [thing] it holds the
 * whole island.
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
    Box(modifier.padding(horizontal = 16.dp).fillMaxWidth().cardIn()) {
        val card = Modifier.padding(top = 22.dp).fillMaxWidth().height(cardHeight)
            .shadow(20.dp, shape, ambientColor = glow.copy(alpha = 0.45f), spotColor = glow.copy(alpha = 0.55f)).clip(shape)
        if (village != null) VillageBackdrop(village, card, emblemSize = 128.dp, minis = false, emblemAt = BiasAlignment(0.10f, 0.1f), emblemAlpha = 0.17f, corner = 34.dp)
        else Box(card.drawBehind {
            drawRect(Brush.linearGradient(listOf(if (dark) Color(0xFF0A3A52) else Color(0xFF0B6E8C), if (dark) Color(0xFF0B5A66) else lerp(primary, Color(0xFF35C6C9), 0.55f)), Offset.Zero, Offset(size.width, size.height)))
            drawCircle(Brush.radialGradient(listOf(SunGold.copy(alpha = if (dark) 0.18f else 0.55f), Color.Transparent), Offset(size.width * 0.86f, 0f), size.width * 0.5f), size.width * 0.5f, Offset(size.width * 0.86f, 0f))
        })
        // The object is taller than the card and breaks out of its top edge, without taking room itself.
        if (thing != null) Box(Modifier.matchParentSize().wrapContentSize(Alignment.TopEnd, unbounded = true)) {
            ThingStage(thing, (village?.primary ?: Color(0xFFEE6A4D)).toArgb(), Modifier.offset(x = 4.dp, y = (-8).dp).size(176.dp))
        }
        // The island brings its own water, which has to end where the card does.
        else Box(Modifier.padding(top = 22.dp).fillMaxWidth().height(cardHeight).clip(shape)) { Box(Modifier.matchParentSize().wrapContentSize(Alignment.TopEnd, unbounded = true)) {
            val spin = rememberSpin(yaw = 0.5f, rest = 0.40f)
            // Village cards are bright in both themes, so the island in them stays in daylight.
            IslandStage(spin, if (dark && village == null) 0f else 1f, Modifier.offset(x = 30.dp, y = (-32).dp).size(236.dp).spinnable(spin), boatColor = (village?.primary ?: Color(0xFFEE6A4D)).toArgb(), distance = 96f, lookY = 3.8f)
        } }
        Column(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = if (village != null) 36.dp else 44.dp).fillMaxWidth(if (thing == null) 0.42f else 0.54f)) {
            if (village != null) Text(village.village, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.82f), modifier = Modifier.riseIn(200))
            KineticText(title, MaterialTheme.typography.displaySmall, ink, startDelay = 120)
            if (subtitle != null) RiseText(subtitle, MaterialTheme.typography.bodySmall, ink.copy(alpha = 0.86f), delayMillis = 260, maxLines = 3)
        }
        if (trailing != null) Box(Modifier.align(Alignment.TopEnd).padding(top = 30.dp, end = 8.dp)) { trailing() }
    }
}
