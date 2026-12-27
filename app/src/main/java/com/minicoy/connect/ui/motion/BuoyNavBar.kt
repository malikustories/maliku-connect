package com.minicoy.connect.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minicoy.connect.ui.theme.Coral
import com.minicoy.connect.ui.theme.LocalDarkTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/** The app colour brightened so it glows on dark water, in both themes. */
@Composable
fun navLamp(): Color {
    val p = MaterialTheme.colorScheme.primary
    return if (LocalDarkTheme.current) lerp(p, Color.White, 0.15f) else lerp(p, Color.White, 0.45f)
}

data class NavTab(val label: String, val icon: ImageVector, val badge: Int = 0, val motion: IconMotion = IconMotion.Breathe)

private val BarHeight = 64.dp
private val Overhang = 22.dp
private val BuoyRadius = 27.dp
private val EdgeFade = 18.dp

/**
 * The tab bar as a raft with one buoy. The buoy marks the open tab: it leaps to the next one, lands
 * and the raft dips under its weight. It can also be dragged straight along the bar. Tapping the
 * open tab makes it hop on the spot.
 */
@Composable
fun BuoyNavBar(tabs: List<NavTab>, selected: Int, replayKey: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val still = rememberReduceMotion()
    val scheme = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current
    val raft = if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest
    val select by rememberUpdatedState(onSelect)

    // Where the buoy is, in tabs; how far through its leap; and how hard it just landed.
    val place = remember { Animatable(selected.toFloat()) }
    val leap = remember { Animatable(1f) }
    val dip = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }

    LaunchedEffect(selected) {
        if (place.value == selected.toFloat()) return@LaunchedEffect
        if (still) { place.snapTo(selected.toFloat()); return@LaunchedEffect }
        launch { leap.snapTo(0f); leap.animateTo(1f, tween(430, easing = LinearEasing)); haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); dip.animateTo(0f, spring(0.28f, 260f), initialVelocity = 11f) }
        launch { place.animateTo(selected.toFloat(), spring(dampingRatio = 0.72f, stiffness = 210f)) }
    }
    LaunchedEffect(replayKey) {
        if (replayKey == 0 || still) return@LaunchedEffect
        leap.snapTo(0f); leap.animateTo(1f, tween(380, easing = LinearEasing)); dip.animateTo(0f, spring(0.28f, 260f), initialVelocity = 9f)
    }

    // The page fades out just above the bar, so posts and cards don't end in a hard line.
    val page = scheme.background
    val fade = modifier.fillMaxWidth().drawBehind {
        val rise = EdgeFade.toPx()
        drawRect(Brush.verticalGradient(listOf(page.copy(alpha = 0f), page), -rise, 0f), Offset(0f, -rise), Size(size.width, rise))
        drawRect(page)
    }
    Box(fade, contentAlignment = Alignment.BottomCenter) {
        BoxWithConstraints(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 12.dp).height(BarHeight + Overhang)
                .pointerInput(tabs.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true; haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                        onDragCancel = { dragging = false },
                        onDragEnd = {
                            dragging = false
                            val to = place.value.roundToInt().coerceIn(0, tabs.size - 1)
                            scope.launch { place.animateTo(to.toFloat(), spring(0.5f, 320f)) }
                            select(to)
                        },
                    ) { change, dx ->
                        change.consume()
                        val before = place.value.roundToInt()
                        scope.launch { place.snapTo((place.value + dx / (size.width / tabs.size)).coerceIn(-0.12f, tabs.size - 0.88f)) }
                        if (place.value.roundToInt() != before) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
                .drawBehind { drawRaft(raft, scheme.outlineVariant, scheme.primary, dark, place.value, tabs.size, hopHeight(leap.value), dip.value) },
        ) {
            Row(Modifier.fillMaxSize().padding(top = Overhang)) {
                tabs.forEachIndexed { i, tab ->
                    Item(tab, i, i == selected, Modifier.weight(1f).fillMaxHeight(), { (1f - abs(place.value - i)).coerceIn(0f, 1f) }, { hopHeight(leap.value) }) {
                        if (i != selected) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        select(i)
                    }
                }
            }
        }
    }
}

private fun hopHeight(p: Float) = if (p >= 1f) 0f else sin(p * PI.toFloat())

private fun DrawScope.drawRaft(raft: Color, edge: Color, buoy: Color, dark: Boolean, at: Float, count: Int, hop: Float, dip: Float) {
    val top = Overhang.toPx() + dip * 7.dp.toPx()
    val w = size.width; val h = size.height
    val corner = 28.dp.toPx()
    val step = w / count
    val cx = step * (at + 0.5f)
    val r = BuoyRadius.toPx()
    // The hollow closes while the buoy is in the air.
    val depth = (r * 0.86f) * (1f - 0.75f * hop)
    val wide = r * 1.62f
    val path = Path().apply {
        moveTo(0f, top + corner)
        quadraticTo(0f, top, corner, top)
        val l = cx - wide; val e = cx + wide
        lineTo(maxOf(l, corner * 0.55f), top)
        cubicTo(cx - wide * 0.50f, top, cx - wide * 0.62f, top + depth, cx, top + depth)
        cubicTo(cx + wide * 0.62f, top + depth, cx + wide * 0.50f, top, minOf(e, w - corner * 0.55f), top)
        lineTo(w - corner, top)
        quadraticTo(w, top, w, top + corner)
        lineTo(w, h - corner); quadraticTo(w, h, w - corner, h)
        lineTo(corner, h); quadraticTo(0f, h, 0f, h - corner)
        close()
    }
    drawIntoCanvas { c ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = raft.toArgb()
            setShadowLayer(16.dp.toPx(), 0f, 6.dp.toPx(), Color(0xFF052031).copy(alpha = if (dark) 0.60f else 0.24f).toArgb())
        }
        c.nativeCanvas.drawPath(path.asAndroidPath(), paint)
    }
    drawPath(path, edge, style = Stroke(1.dp.toPx()))
    // The buoy, squashed for a moment when it lands.
    val squash = (dip * 0.55f).coerceIn(-0.25f, 0.25f)
    val c = Offset(cx, top + depth - r + 1.dp.toPx() - hop * 20.dp.toPx() + dip * 4.dp.toPx())
    val rx = r * 0.90f * (1f + squash); val ry = r * 0.90f * (1f - squash)
    drawOval(Color(0xFF052031), Offset(c.x - rx, c.y - ry + 4.dp.toPx()), Size(rx * 2, ry * 2), alpha = 0.20f)
    drawOval(buoy, Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2))
    drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.42f), Color.Transparent), c + Offset(-rx * 0.35f, -ry * 0.5f), rx * 1.15f), Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2))
}

@Composable
private fun Item(tab: NavTab, index: Int, selected: Boolean, modifier: Modifier, lift: () -> Float, hop: () -> Float, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val idle = scheme.onSurfaceVariant
    Box(
        modifier
            .semantics {
                contentDescription = if (tab.badge > 0) "${tab.label}, ${tab.badge} unread" else tab.label
                this.selected = selected
            }
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer {
            val k = lift()
            // Resting icons sit a little high, above their name; the picked one is up on the buoy.
            translationY = -(9f + k * 22f).dp.toPx() - k * hop() * 20.dp.toPx()
            val s = 1f + 0.10f * k; scaleX = s; scaleY = s
            rotationZ = k * hop() * (if (index % 2 == 0) 14f else -14f)
        }) {
            AnimatedIcon(tab.icon, tab.motion, if (selected) scheme.onPrimary else idle, Modifier.size(23.dp), intensity = if (selected) 1f else 0.45f, accent = if (selected) scheme.onPrimary else idle)
            if (tab.badge > 0) Box(
                Modifier.align(Alignment.TopEnd).offset(x = 11.dp, y = (-8).dp).defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .background(Coral, CircleShape).border(2.dp, if (LocalDarkTheme.current) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest, CircleShape).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (tab.badge > 99) "99+" else tab.badge.toString(), color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp), textAlign = TextAlign.Center)
            }
        }
        // Every tab says what it is. Very large text sizes are held back here so the five names still fit.
        val here = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(here.density, here.fontScale.coerceAtMost(1.2f))) {
            Text(
                tab.label, color = if (selected) scheme.primary else idle, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            )
        }
    }
}
