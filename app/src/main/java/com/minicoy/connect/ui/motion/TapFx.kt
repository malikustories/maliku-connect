package com.minicoy.connect.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositeKeyHashCode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.theme.Coral
import com.minicoy.connect.ui.theme.SunGold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What a button does when it's tapped. Each has its own movement and its own little scene around it. */
enum class TapFx(internal val millis: Int) {
    /** Squashes like jelly and throws up drops of water. */
    Splash(620),
    /** Jumps and bursts into confetti. */
    Confetti(760),
    /** The label sails off to the right and comes back in from the left. */
    Sail(620),
    /** Bobs up as bubbles rise past it. */
    Bubbles(820),
    /** Rays of sun open around it. */
    Sunrise(640),
    /** Turns over once, like a card. */
    Flip(560),
    /** A wave fills it from below and drains away. */
    Tide(900),
    /** Rings spread from the fingertip. */
    Ripple(700),
    /** Shakes like a ringing bell. */
    Ring(680),
    /** Lands with a thump and a puff of sand. */
    Stamp(460),
    /** Small hearts float off. */
    Hearts(840),
    /** Spins once with a trailing arc. */
    Whirl(600);

    companion object {
        /** Everything that suits a small round icon. */
        internal val forIcons = listOf(Splash, Whirl, Sunrise, Flip, Bubbles, Ripple, Ring, Stamp, Sail)

        /** The scene that fits what the button says, or null to use the button's own. */
        fun forLabel(label: String): TapFx? {
            val l = label.lowercase()
            fun has(vararg w: String) = w.any { it in l }
            return when {
                has("call", "remind", "notif") -> Ring
                has("wish", "congrat", "create", "publish", "share a post", "vote") -> Confetti
                has("follow", "donor", "thank") -> Hearts
                has("send", "share", "message", "open email", "next", "continue") -> Sail
                has("save", "confirm", "done", "mark", "accept", "approve") -> Stamp
                has("log in", "sign in", "account", "join") -> Tide
                has("try again", "refresh", "retry", "resend", "reset") -> Whirl
                has("order", "add", "post") -> Splash
                has("edit", "change", "switch") -> Flip
                has("cancel", "close", "not now", "later") -> Bubbles
                else -> null
            }
        }
    }
}

/** Runs one button's tap scene. */
@Stable
class TapFxState internal constructor(val fx: TapFx, private val scope: CoroutineScope, private val haptics: HapticFeedback, private val still: Boolean) {
    internal val p = Animatable(1f)
    internal var at by mutableStateOf(Offset.Unspecified)
    internal val running get() = p.value < 1f

    fun fire() {
        haptics.performHapticFeedback(if (fx == TapFx.Stamp) HapticFeedbackType.Confirm else HapticFeedbackType.ContextClick)
        if (still) return
        scope.launch { p.snapTo(0f); p.animateTo(1f, tween(fx.millis, easing = LinearEasing)) }
    }
}

/** A tap scene for this place in the app. With no [fx] given, each button keeps one of its own. */
@Composable
fun rememberTapFx(fx: TapFx? = null, icon: Boolean = false): TapFxState {
    val here = currentCompositeKeyHashCode
    val choice = remember(fx, here) {
        fx ?: (if (icon) TapFx.forIcons else TapFx.entries).let { it[((here xor (here ushr 17)).toInt() and 0x7FFFFFFF) % it.size] }
    }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val still = rememberReduceMotion()
    return remember(choice, still) { TapFxState(choice, scope, haptics, still) }
}

private fun decay(p: Float, turns: Float, fall: Float = 4.2f) = exp(-p * fall) * sin(p * turns * 2f * PI.toFloat())
private fun out(p: Float) = 1f - (1f - p) * (1f - p) * (1f - p)

/** Moves the label or icon itself. Put it on the content inside the button. */
fun Modifier.tapFxContent(s: TapFxState): Modifier = this.graphicsLayer { if (s.running) moveContent(s.fx, s.p.value) }

private fun GraphicsLayerScope.moveContent(fx: TapFx, p: Float) {
    when (fx) {
        TapFx.Splash -> { val k = decay(p, 2.4f) * 0.30f; scaleX = 1f + k; scaleY = 1f - k }
        TapFx.Confetti -> { val jump = abs(sin(p * PI.toFloat() * 2f)) * (1f - p); translationY = -jump * 13.dp.toPx(); rotationZ = decay(p, 2f) * 9f }
        TapFx.Sail -> {
            val w = size.width * 0.9f + 34.dp.toPx()
            if (p < 0.45f) { val q = p / 0.45f; translationX = q * q * w; alpha = 1f - q; rotationZ = -5f * q }
            else { val q = out((p - 0.45f) / 0.55f); translationX = -(1f - q) * w * 0.7f; alpha = q; rotationZ = 4f * (1f - q) }
        }
        TapFx.Bubbles -> { translationY = -sin(p * PI.toFloat()) * 7.dp.toPx() + decay(p, 2f) * 3.dp.toPx(); rotationZ = sin(p * 9f) * 3f * (1f - p) }
        TapFx.Sunrise -> { val k = 1f + 0.22f * sin(p * PI.toFloat()) ; scaleX = k; scaleY = k }
        TapFx.Flip -> { cameraDistance = 14f; rotationX = out(p) * 360f }
        TapFx.Tide -> { translationY = -sin(p * PI.toFloat() * 2f) * 4.dp.toPx() * (1f - p); rotationZ = sin(p * 12f) * 2.4f * (1f - p) }
        TapFx.Ripple -> { val k = 1f - 0.13f * exp(-p * 7f); scaleX = k; scaleY = k }
        TapFx.Ring -> rotationZ = decay(p, 5f, 3.4f) * 19f
        TapFx.Stamp -> { val k = if (p < 0.28f) 1.5f - 0.6f * (p / 0.28f) else 1f - 0.1f * exp(-(p - 0.28f) * 9f); scaleX = k; scaleY = k; rotationZ = if (p < 0.28f) -8f * (1f - p / 0.28f) else 0f }
        TapFx.Hearts -> { val b = 1f + 0.20f * abs(sin(p * PI.toFloat() * 2f)) * (1f - p); scaleX = b; scaleY = b }
        TapFx.Whirl -> { rotationZ = out(p) * 360f; val k = 1f - 0.18f * sin(p * PI.toFloat()); scaleX = k; scaleY = k }
    }
}

/** Draws the scene around (and over) the button. Put it outside any clipping. */
fun Modifier.tapFxScene(s: TapFxState, color: Color): Modifier = this.drawWithContent {
    drawContent()
    if (s.running) scene(s.fx, s.p.value, color, if (s.at == Offset.Unspecified) center else s.at)
}

/** A wave rising inside the button and draining away; only for [TapFx.Tide]. Goes between background and label. */
fun Modifier.tapFxTide(s: TapFxState, color: Color): Modifier = this.drawWithContent {
    if (s.running && s.fx == TapFx.Tide) {
        val p = s.p.value
        val fill = sin(p * PI.toFloat())
        // The sea is the app's one pixel-art thing, so this wave steps in squares too.
        val px = 3.dp.toPx()
        var x = 0f
        while (x < size.width) {
            val crest = sin(x / size.width * 7f + p * 14f) * 3f + sin(x / size.width * 17f - p * 9f) * 1.4f
            val top = size.height - floor((size.height / px + 6f) * fill + crest) * px
            if (top < size.height) {
                drawRect(color.copy(alpha = 0.40f), Offset(x, top), Size(px + 0.5f, size.height - top))
                drawRect(Color.White.copy(alpha = 0.85f), Offset(x, top), Size(px + 0.5f, px))
            }
            x += px
        }
    }
    drawContent()
}

private fun DrawScope.scene(fx: TapFx, p: Float, color: Color, at: Offset) {
    val c = center
    val rx = size.width / 2f; val ry = size.height / 2f
    val light = lerp(color, Color.White, 0.45f)
    fun edge(a: Float, grow: Float = 0f) = Offset(c.x + cos(a) * (rx + grow), c.y + sin(a) * (ry + grow))
    when (fx) {
        TapFx.Splash -> repeat(11) { i ->
            val a = PI.toFloat() * (1.08f + 0.84f * i / 10f)
            val v = (34 + (i * 37 % 23)).dp.toPx()
            val s0 = Offset(c.x + cos(a) * rx * 0.8f, c.y - ry * 0.7f)
            val pos = Offset(s0.x + cos(a) * v * p * 1.1f, s0.y + sin(a) * v * p * 1.5f + 62.dp.toPx() * p * p)
            drawCircle(if (i % 3 == 0) light else color, (2.2f + i % 3).dp.toPx() * (1f - p * 0.7f), pos, alpha = 1f - p)
        }
        TapFx.Confetti -> repeat(16) { i ->
            val a = i * 2.399f
            val far = (30 + (i * 29 % 34)).dp.toPx() * out(p)
            val pos = Offset(c.x + cos(a) * (rx * 0.6f + far), c.y + sin(a) * (ry * 0.5f + far) + 40.dp.toPx() * p * p)
            val col = when (i % 4) { 0 -> color; 1 -> SunGold; 2 -> Coral; else -> light }
            rotate(p * 520f + i * 40f, pos) { drawRoundRect(col, Offset(pos.x - 3.dp.toPx(), pos.y - 1.6.dp.toPx()), Size(6.dp.toPx(), 3.2.dp.toPx() * abs(cos(p * 11f + i))), CornerRadius(1.dp.toPx()), alpha = (1f - p) * 1f) }
        }
        TapFx.Sail -> repeat(4) { i ->
            val y = c.y + (i - 1.5f) * ry * 0.42f
            val x0 = c.x - rx + size.width * out(p) * (0.7f + 0.1f * i)
            drawLine(light, Offset(x0 - 26.dp.toPx() * (1f - p), y), Offset(x0, y), 2.dp.toPx(), StrokeCap.Round, alpha = (1f - p) * 0.8f)
        }
        TapFx.Bubbles -> repeat(9) { i ->
            val x = c.x + ((i * 0.618f % 1f) - 0.5f) * size.width * 0.95f + sin(p * 8f + i) * 5.dp.toPx()
            val q = (p * 1.3f - i * 0.03f).coerceIn(0f, 1f)
            drawCircle(light, (2.5f + i % 4 * 1.3f).dp.toPx(), Offset(x, c.y + ry - (size.height + 30.dp.toPx()) * q), alpha = (1f - q) * 0.9f, style = Stroke(1.5.dp.toPx()))
        }
        TapFx.Sunrise -> repeat(14) { i ->
            val a = i * 2f * PI.toFloat() / 14f + p * 0.5f
            val g = out(p) * 18.dp.toPx()
            drawLine(if (i % 2 == 0) SunGold else color, edge(a, 5.dp.toPx() + g * 0.5f), edge(a, 5.dp.toPx() + g + (if (i % 2 == 0) 7 else 3).dp.toPx() * (1f - p)), 2.5.dp.toPx(), StrokeCap.Round, alpha = 1f - p)
        }
        TapFx.Flip, TapFx.Tide -> Unit
        TapFx.Ripple -> repeat(3) { i ->
            val q = (p * 1.35f - i * 0.17f).coerceIn(0f, 1f)
            if (q > 0f) drawCircle(light, (rx.coerceAtMost(90.dp.toPx()) + 26.dp.toPx()) * out(q), at, alpha = (1f - q) * 0.75f, style = Stroke((3f * (1f - q) + 0.5f).dp.toPx()))
        }
        TapFx.Ring -> for (s in listOf(-1f, 1f)) repeat(2) { i ->
            val q = (p * 1.4f - i * 0.22f).coerceIn(0f, 1f)
            val r = 9.dp.toPx() + 12.dp.toPx() * q
            val o = Offset(c.x + s * (rx + 1.dp.toPx()), c.y)
            if (q > 0f) drawArc(color, if (s > 0) -42f else 138f, 84f, false, Offset(o.x - r, o.y - r), Size(r * 2, r * 2), alpha = 1f - q, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
        }
        TapFx.Stamp -> if (p > 0.24f) { val q = (p - 0.24f) / 0.76f; repeat(12) { i ->
            val a = i * 2f * PI.toFloat() / 12f
            drawCircle(lerp(SunGold, Color(0xFFE8CFA0), 0.6f), (3.4f - i % 3 * 0.7f).dp.toPx() * (1f - q * 0.5f), edge(a, 2.dp.toPx() + out(q) * 14.dp.toPx()), alpha = (1f - q) * 0.9f)
        } }
        TapFx.Hearts -> repeat(7) { i ->
            val q = (p * 1.25f - i * 0.035f).coerceIn(0f, 1f)
            val x = c.x + (i - 3) * minOf(rx * 0.28f, 22.dp.toPx()) + sin(q * 6f + i * 2f) * 6.dp.toPx()
            drawHeart(Offset(x, c.y - ry * 0.5f - 46.dp.toPx() * out(q) - (i % 3) * 8.dp.toPx() * q), (5f + i % 3 * 1.6f).dp.toPx() * (0.5f + 0.5f * out((q * 3f).coerceAtMost(1f))), if (i % 2 == 0) Coral else color, 1f - q)
        }
        TapFx.Whirl -> { val r = minOf(rx, ry) + 7.dp.toPx(); repeat(2) { i -> drawArc(if (i == 0) color else SunGold, out(p) * 420f + i * 180f, 90f * (1f - p), false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), alpha = 1f - p, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) } }
    }
}

internal fun DrawScope.drawHeart(at: Offset, r: Float, color: Color, alpha: Float = 1f) {
    val path = Path().apply {
        moveTo(at.x, at.y + r)
        cubicTo(at.x - r * 1.5f, at.y - r * 0.1f, at.x - r * 0.8f, at.y - r * 1.15f, at.x, at.y - r * 0.35f)
        cubicTo(at.x + r * 0.8f, at.y - r * 1.15f, at.x + r * 1.5f, at.y - r * 0.1f, at.x, at.y + r)
        close()
    }
    drawPath(path, color, alpha = alpha.coerceIn(0f, 1f))
}
