package com.minicoy.connect.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.theme.LocalDarkTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * Light and dark as a small window on the lagoon. By day the sun stands over the water with clouds
 * drifting past; switching sends it down into the sea on one side, and it comes up on the other as
 * the moon, under a sky filling with stars. Tap it, or drag the sun across. The whole app then
 * changes in a circle that grows from here ([ThemeRevealHost]).
 */
@Composable
fun ThemeToggle(modifier: Modifier = Modifier, compact: Boolean = false) {
    val dark = LocalDarkTheme.current
    val switcher = LocalThemeSwitcher.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val still = rememberReduceMotion()
    // Where the reveal starts: kept in a plain holder so moving the switch never recomposes it.
    val middle = remember { floatArrayOf(0f, 0f) }
    val p = remember { Animatable(if (dark) 1f else 0f) }
    LaunchedEffect(dark) { val to = if (dark) 1f else 0f; if (still) p.snapTo(to) else p.animateTo(to, spring(dampingRatio = 0.66f, stiffness = 95f)) }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.38f, stiffness = 620f), label = "sink")
    val time = rememberIdleTime()
    val w = if (compact) 66.dp else 76.dp
    val h = if (compact) 34.dp else 39.dp

    fun switchTo(night: Boolean) {
        haptics.performHapticFeedback(if (night) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
        switcher?.switchTo(night, Offset(middle[0], middle[1]))
    }

    Box(
        modifier
            .minimumInteractiveComponentSize()
            .semantics {
                contentDescription = "Dark theme"
                stateDescription = if (dark) "On" else "Off"
            }
            .draggable(
                rememberDraggableState { dx -> scope.launch { p.snapTo((p.value + dx / (w.value * 1.6f)).coerceIn(-0.04f, 1.04f)) } },
                Orientation.Horizontal,
                onDragStopped = {
                    val night = p.value > 0.5f
                    if (night != dark && switcher != null) switchTo(night) else p.animateTo(if (dark) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 160f))
                },
            )
            .toggleable(value = dark, interactionSource = source, indication = null, role = Role.Switch, onValueChange = { switchTo(it) }),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier.size(w, h + 3.dp).onGloballyPositioned { c ->
                val pos = c.positionInRoot()
                middle[0] = pos.x + c.size.width / 2f
                middle[1] = pos.y + c.size.height / 2f
            },
        ) { drawLagoon(p.value, time.value, sink) }
    }
}

private val DaySky = listOf(Color(0xFF3FAFE8), Color(0xFFBDEBF6))
private val NightSky = listOf(Color(0xFF07122B), Color(0xFF27477E))
private val Stars = listOf(Offset(0.14f, 0.26f), Offset(0.27f, 0.50f), Offset(0.38f, 0.20f), Offset(0.50f, 0.42f), Offset(0.09f, 0.55f), Offset(0.60f, 0.16f))

internal fun DrawScope.drawLagoon(p: Float, t: Float, sink: Float) {
    val q = p.coerceIn(0f, 1f)
    val edge = 3.dp.toPx()
    val w = size.width; val h = size.height - edge
    val round = CornerRadius(h / 2f)
    // A solid key like the app's other buttons: a darker edge below, sinking under the finger.
    drawRoundRect(lerp(Color(0xFF1C6E8E), Color(0xFF020813), q), Offset(0f, edge), Size(w, h), round)
    translate(top = edge * sink) {
        val glass = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, round)) }
        clipPath(glass) {
            drawRect(Brush.verticalGradient(listOf(lerp(DaySky[0], NightSky[0], q), lerp(DaySky[1], NightSky[1], q)), endY = h), size = Size(w, h))
            // Stars come out one after another.
            Stars.forEachIndexed { i, s ->
                val a = ((q - 0.45f - i * 0.06f) / 0.22f).coerceIn(0f, 1f) * (0.55f + 0.45f * sin(t * (1.6f + i * 0.35f) + i * 1.9f))
                if (a <= 0f) return@forEachIndexed
                val at = Offset(s.x * w, s.y * h); val r = (if (i % 3 == 0) 2.6f else 1.5f).dp.toPx()
                if (i % 3 == 0) { drawLine(Color.White, at - Offset(r, 0f), at + Offset(r, 0f), 1.dp.toPx(), StrokeCap.Round, alpha = a); drawLine(Color.White, at - Offset(0f, r), at + Offset(0f, r), 1.dp.toPx(), StrokeCap.Round, alpha = a) }
                else drawCircle(Color.White, r * 0.55f, at, alpha = a)
            }
            // Sun on the way down, moon on the way up: they change places under the water.
            val r = h * 0.29f
            val x = h * 0.52f + (w - h * 1.04f) * p
            val y = h * 0.43f + sin(q * PI.toFloat()) * h * 0.86f
            val c = Offset(x, y)
            if (q < 0.5f) {
                drawCircle(Brush.radialGradient(listOf(Color(0x99FFF0B0), Color.Transparent), c, r * 2.3f), r * 2.3f, c)
                repeat(10) { k ->
                    val a = t * 0.5f + p * 7f + k * PI.toFloat() / 5f
                    val far = r * (if (k % 2 == 0) 1.52f else 1.34f)
                    drawLine(Color(0xFFFFD257), c + Offset(cos(a), sin(a)) * (r * 1.16f), c + Offset(cos(a), sin(a)) * far, 1.8.dp.toPx(), StrokeCap.Round)
                }
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6CF), Color(0xFFFFCB45), Color(0xFFFFA927)), c - Offset(r * 0.35f, r * 0.4f), r * 1.7f), r, c)
            } else {
                drawCircle(Brush.radialGradient(listOf(Color(0x66BFD8FF), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE9E6D6), Color(0xFFBFC3CE)), c - Offset(r * 0.35f, r * 0.4f), r * 1.8f), r, c)
                val spin = (1f - p) * 5f
                listOf(Triple(0.42f, 0.4f, 0.24f), Triple(0.50f, 2.5f, 0.17f), Triple(0.34f, 4.4f, 0.14f)).forEach { (d, a, s) ->
                    drawCircle(Color(0xFFB4B8C4), r * s, c + Offset(cos(a + spin), sin(a + spin)) * (r * d), alpha = 0.75f)
                }
            }
            // Clouds slide off as night falls.
            val away = q * w * 0.7f
            cloud(Offset(w * 0.70f + sin(t * 0.5f) * 2.dp.toPx() + away, h * 0.38f), h * 0.115f, 1f - q)
            cloud(Offset(w * 0.86f - sin(t * 0.4f + 1f) * 2.dp.toPx() + away, h * 0.60f), h * 0.090f, (1f - q) * 0.85f)
            // The lagoon, in the same pixel waves as the sea under every page. It splashes as they pass through.
            val px = 2.dp.toPx()
            val stir = sin(q * PI.toFloat())
            val water = lerp(Color(0xFF45CBCB), Color(0xFF0B4A6B), q); val foam = lerp(Color.White, Color(0xFF9CFBFF), q); val deep = lerp(Color(0xFF23AABD), Color(0xFF07304A), q)
            var i = 0
            while (i * px < w) {
                val near = (1f - abs(i * px - x) / (h * 0.7f)).coerceAtLeast(0f)
                val up = floor(h * 0.235f / px + sin(i * 0.34f + t * 1.8f) * 0.8f + sin(i * 0.17f - t * 1.1f) * 0.6f + near * stir * 3.4f)
                val top = h - up * px
                drawRect(water, Offset(i * px, top), Size(px + 0.6f, h - top))
                drawRect(deep, Offset(i * px, h - floor(up * 0.42f) * px), Size(px + 0.6f, h))
                drawRect(foam, Offset(i * px, top), Size(px + 0.6f, px))
                i++
            }
            // Light on the glass.
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.Transparent), endY = h * 0.42f), size = Size(w, h * 0.42f), alpha = 1f - 0.55f * q)
        }
        drawRoundRect(lerp(Color.White, Color(0xFF6E9CC8), q), Offset(0.75.dp.toPx(), 0.75.dp.toPx()), Size(w - 1.5.dp.toPx(), h - 1.5.dp.toPx()), round, alpha = 0.70f - 0.25f * q, style = Stroke(1.5.dp.toPx()))
    }
}

private fun DrawScope.cloud(at: Offset, r: Float, alpha: Float) {
    if (alpha <= 0.01f) return
    val puff = Path().apply {
        listOf(Offset(-1.25f, 0.12f) to 0.72f, Offset(-0.35f, -0.35f) to 1.0f, Offset(0.65f, -0.10f) to 0.82f, Offset(1.35f, 0.22f) to 0.58f).forEach { (o, k) ->
            val one = Path().apply { addOval(androidx.compose.ui.geometry.Rect(at + o * r, r * k)) }
            op(this, one, androidx.compose.ui.graphics.PathOperation.Union)
        }
    }
    drawPath(puff, Color.White, alpha = alpha * 0.95f)
}
