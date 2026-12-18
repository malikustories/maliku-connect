package com.minicoy.connect.ui.motion

import androidx.compose.material3.Text
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.theme.Lagoon
import com.minicoy.connect.ui.theme.OceanNavy
import kotlin.math.PI
import kotlin.math.sin

/**
 * Tab header as a living ocean card: navy-to-accent water, a breathing sun glow, bubbles rising
 * and three wave layers rolling along the bottom edge. The title types itself in letter by letter.
 */
@Composable
fun WaveHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
    illustration: ImageVector? = null,
    motion: IconMotion = IconMotion.Breathe,
    trailing: (@Composable () -> Unit)? = null,
) {
    val village = com.minicoy.connect.ui.theme.LocalVillageTheme.current
    if (village != null) { VillageHeader(village, title, modifier, subtitle, trailing); return }
    val time = rememberSceneTime()
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .heightIn(min = 136.dp)
            .cardIn()
            .shadow(18.dp, shape, ambientColor = OceanNavy.copy(alpha = 0.35f), spotColor = OceanNavy.copy(alpha = 0.45f))
            .clip(shape)
            .drawBehind { drawOcean(time.value, accent) },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 24.dp, bottom = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                KineticText(title, MaterialTheme.typography.headlineLarge, Color.White, startDelay = 150)
                if (subtitle != null) RiseText(
                    subtitle,
                    MaterialTheme.typography.bodyMedium,
                    Color.White.copy(alpha = 0.78f),
                    delayMillis = 250 + title.length * 28,
                    maxLines = 2,
                )
            }
            // The tab's own icon, large and softly alive, sitting in the water like a buoy.
            if (illustration != null) Box(
                Modifier.padding(start = 8.dp).size(56.dp).background(Color.White.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedIcon(illustration, motion, Color.White.copy(alpha = 0.92f), Modifier.size(28.dp), accent = navLamp())
            }
            if (trailing != null) {
                if (illustration != null) Spacer(Modifier.width(8.dp))
                trailing()
            }
        }
    }
}

private val bubbleSeeds = List(12) { i ->
    floatArrayOf(((i * 0.618f) % 1f), 0.06f + (i % 4) * 0.035f, 2f + (i % 3), (i * 0.37f) % 1f)
}

internal fun DrawScope.drawOcean(t: Float, accent: Color) {
    val w = size.width; val h = size.height
    drawRect(Brush.linearGradient(listOf(OceanNavy, accent), start = Offset(0f, 0f), end = Offset(w, h * 1.4f)))
    // Breathing sun glow, top right
    val pulse = 1f + 0.06f * sin(t * 2f * PI.toFloat() / 5f)
    drawCircle(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(w * 0.9f, h * 0.05f), radius = w * 0.45f * pulse,
        ),
        radius = w * 0.45f * pulse, center = Offset(w * 0.9f, h * 0.05f),
    )
    // Bubbles drifting up, fading near the top
    bubbleSeeds.forEach { (x, speed, r, phase) ->
        val p = ((t * speed + phase) % 1f)
        val y = h + 8.dp.toPx() - p * (h + 16.dp.toPx())
        val wobble = sin((t + phase * 10f) * 1.7f) * 6.dp.toPx()
        drawCircle(
            Color.White.copy(alpha = 0.16f * (1f - p)),
            radius = r.dp.toPx(),
            center = Offset(x * w + wobble, y),
        )
    }
    // Three wave layers along the bottom
    wave(t * 0.6f, h - 30.dp.toPx(), 6.dp.toPx(), w * 0.9f, Color.White.copy(alpha = 0.08f))
    wave(-t * 0.9f + 1f, h - 20.dp.toPx(), 5.dp.toPx(), w * 0.7f, Color.White.copy(alpha = 0.12f))
    wave(t * 1.2f + 2f, h - 11.dp.toPx(), 4.dp.toPx(), w * 0.55f, Color.White.copy(alpha = 0.18f))
}

private fun DrawScope.wave(phase: Float, base: Float, amp: Float, length: Float, color: Color) {
    val w = size.width
    val path = Path().apply {
        moveTo(0f, size.height)
        var x = 0f
        val step = 6.dp.toPx()
        while (x <= w + step) {
            lineTo(x, base + amp * sin(2f * PI.toFloat() * x / length + phase))
            x += step
        }
        lineTo(w, size.height); close()
    }
    drawPath(path, color)
}


/** The tab header in village colours: primary and secondary mixed, the emblem drifting behind. */
@Composable
fun VillageHeader(
    village: com.minicoy.connect.ui.theme.VillageTheme,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(32.dp)
    val ink = village.onGradient
    com.minicoy.connect.ui.theme.VillageBackdrop(
        village,
        modifier.padding(horizontal = 16.dp).fillMaxWidth().heightIn(min = 136.dp).cardIn()
            .shadow(18.dp, shape, ambientColor = village.primary.copy(alpha = 0.4f), spotColor = village.primary.copy(alpha = 0.5f))
            .clip(shape),
        emblemSize = 120.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 24.dp, bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                KineticText(title, MaterialTheme.typography.headlineLarge, ink, startDelay = 150)
                if (subtitle != null) RiseText(subtitle, MaterialTheme.typography.bodyMedium, ink.copy(alpha = 0.82f), delayMillis = 250 + title.length * 28, maxLines = 2)
                Text(village.village, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.7f), modifier = Modifier.padding(top = 6.dp))
            }
            if (trailing != null) trailing()
        }
    }
}
