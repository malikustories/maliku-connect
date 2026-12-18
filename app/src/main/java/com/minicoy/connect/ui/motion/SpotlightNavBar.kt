package com.minicoy.connect.ui.motion

import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.minicoy.connect.ui.theme.Coral
import com.minicoy.connect.ui.theme.OceanNavy
import kotlin.math.min

// The tab menu's palette, recoloured for the island: deep ocean pill, lagoon-aqua lamp.
private val NavInk = Color(0xFF0B1C27)
private val NavBorder = Color(0xFF1A3141)
private val IconIdle = Color(0xFF6A8090)
val Aqua = Color(0xFF7FE6DD)

/**
 * The lamp colour: the chosen app colour, brightened so it glows on the dark ocean pill in both themes.
 */
@Composable
fun navLamp(): Color {
    val p = androidx.compose.material3.MaterialTheme.colorScheme.primary
    return if (com.minicoy.connect.ui.theme.LocalDarkTheme.current) androidx.compose.ui.graphics.lerp(p, Color.White, 0.15f)
    else androidx.compose.ui.graphics.lerp(p, Color.White, 0.45f)
}

/** The tab bar's dark pill, tinted with the village's colours when a village theme is on. */
@Composable
private fun navInk(): Color = com.minicoy.connect.ui.theme.LocalVillageTheme.current?.let {
    androidx.compose.ui.graphics.lerp(NavInk, it.primary, 0.28f)
} ?: NavInk

@Composable
private fun navBorder(): Color = com.minicoy.connect.ui.theme.LocalVillageTheme.current?.let {
    androidx.compose.ui.graphics.lerp(NavBorder, it.primary, 0.45f)
} ?: NavBorder

data class NavTab(val label: String, val icon: ImageVector, val badge: Int = 0, val motion: IconMotion = IconMotion.Breathe)

/**
 * Floating spotlight tab bar (from "Navigation Tab Menu Vol. 1"): the selected tab gets a lamp bar
 * on the top edge, a light beam that unfolds downwards and a single laser-scan sweep. Tapping the
 * selected tab again replays the scan.
 */
@Composable
fun SpotlightNavBar(
    tabs: List<NavTab>,
    selected: Int,
    replayKey: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Centred and capped so it stays a comfortable pill on tablets and in landscape.
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) { Box(
        Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
            .shadow(24.dp, CircleShape, ambientColor = OceanNavy, spotColor = OceanNavy)
            .clip(CircleShape)
            .background(navInk())
            .border(1.dp, navBorder(), CircleShape)
            .drawWithContent {
                drawContent()
                // Inner top highlight (inset 0 1px 0 rgba(255,255,255,.08))
                val r = size.height / 2
                drawLine(Color.White.copy(alpha = 0.08f), Offset(r, 0.5f), Offset(size.width - r, 0.5f), 1.dp.toPx())
            }
            .padding(horizontal = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(66.dp)) {
            tabs.forEachIndexed { i, tab ->
                SpotlightItem(
                    tab = tab,
                    selected = i == selected,
                    replayKey = if (i == selected) replayKey else 0,
                    onClick = { onSelect(i) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    } }
}

@Composable
private fun SpotlightItem(tab: NavTab, selected: Boolean, replayKey: Int, onClick: () -> Unit, modifier: Modifier) {
    val ease = Motion.EaseSmooth
    val lamp = navLamp()
    val on by animateFloatAsState(if (selected) 1f else 0f, tween(if (selected) 600 else 350, easing = ease), label = "on")
    val beam by animateFloatAsState(if (selected) 1f else 0f, tween(if (selected) 850 else 500, easing = ease), label = "beam")
    val iconColor by animateColorAsState(if (selected) Color.White else IconIdle, tween(400), label = "tint")
    val scan = remember { Animatable(1f) }
    LaunchedEffect(selected, replayKey) {
        if (selected) {
            scan.snapTo(0f)
            scan.animateTo(1f, tween(1150, easing = ease))
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.94f else 1f, tween(220, easing = ease), label = "press")

    Box(
        modifier
            .semantics {
                contentDescription = if (tab.badge > 0) "${tab.label}, ${tab.badge} unread" else tab.label
                this.selected = selected
            }
            .clickable(interaction, indication = null, role = Role.Tab, onClick = onClick)
            .graphicsLayer { scaleX = press; scaleY = press }
            .drawBehind {
                val cx = size.width / 2
                // 1. Lamp bar hanging from the top edge
                if (on > 0.01f) {
                    val bw = 36.dp.toPx(); val bh = 4.dp.toPx()
                    val y = -6.dp.toPx() * (1f - on)
                    drawRoundRect(
                        lamp.copy(alpha = 0.28f * on),
                        topLeft = Offset(cx - bw / 2 - 6.dp.toPx(), y - 2.dp.toPx()),
                        size = Size(bw + 12.dp.toPx(), bh + 8.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx()),
                    )
                    drawRoundRect(lamp.copy(alpha = on), Offset(cx - bw / 2, y - bh), Size(bw, bh * 2), CornerRadius(bh))
                }
                // 2. Spotlight beam: a trapezoid that unfolds from 10% to full height
                if (beam > 0.01f) {
                    val bw = min(66.dp.toPx(), size.width * 0.96f)
                    val top = 4.dp.toPx()
                    val h = (size.height - top) * (0.1f + 0.9f * beam)
                    val path = Path().apply {
                        moveTo(cx - bw * 0.24f, top); lineTo(cx + bw * 0.24f, top)
                        lineTo(cx + bw * 0.46f, top + h); lineTo(cx - bw * 0.46f, top + h); close()
                    }
                    drawPath(
                        path,
                        Brush.verticalGradient(
                            0f to lamp.copy(alpha = 0.22f * beam),
                            0.2f to lamp.copy(alpha = 0.2f * beam),
                            1f to Color.Transparent,
                            startY = top, endY = top + h,
                        ),
                    )
                }
                // 3. Laser scan: one sweep from the lamp to the floor
                val s = scan.value
                if (selected && s < 1f) {
                    val y = lerp(4.dp.toPx(), size.height - 6.dp.toPx(), s)
                    val a = when {
                        s < 0.2f -> s / 0.2f * 0.95f
                        s < 0.65f -> lerp(0.95f, 0.8f, (s - 0.2f) / 0.45f)
                        else -> lerp(0.8f, 0f, (s - 0.65f) / 0.35f)
                    }
                    val sx = when {
                        s < 0.2f -> lerp(0.4f, 0.85f, s / 0.2f)
                        s < 0.65f -> lerp(0.85f, 1f, (s - 0.2f) / 0.45f)
                        else -> lerp(1f, 0.5f, (s - 0.65f) / 0.35f)
                    }
                    val half = 23.dp.toPx() * sx
                    drawLine(lamp.copy(alpha = a * 0.45f), Offset(cx - half, y), Offset(cx + half, y), 6.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = a), Offset(cx - half, y), Offset(cx + half, y), 2.dp.toPx(), StrokeCap.Round)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.graphicsLayer { translationY = -8.dp.toPx() * on }
                .drawBehind {
                    if (on > 0.01f) drawCircle(
                        Brush.radialGradient(listOf(lamp.copy(alpha = 0.3f * on), Color.Transparent)),
                        radius = size.minDimension,
                    )
                },
        ) {
            // Always gently alive; the selected tab moves a little more.
            AnimatedIcon(tab.icon, tab.motion, iconColor, Modifier.size(22.dp), intensity = 0.5f + 0.5f * on, accent = lamp)
            if (tab.badge > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-7).dp)
                        .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                        .background(Coral, CircleShape)
                        .border(2.dp, navInk(), CircleShape)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (tab.badge > 99) "99+" else tab.badge.toString(),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        // The label comes up into the spotlight under the active icon.
        Text(
            tab.label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp)
                .graphicsLayer { alpha = on; translationY = 6.dp.toPx() * (1f - on) },
        )
    }
}
