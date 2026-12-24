package com.minicoy.connect.ui.motion

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * How an icon lives while idle. Each is small and suited to what the icon shows; the icon itself is
 * always drawn as designed, only moved or decorated around it.
 */
enum class IconMotion {
    /** Static. */
    None,
    /** Drifts gently up and down (profile, education). */
    Float,
    /** Slow in-and-out breath from the centre. */
    Breathe,
    /** Breath anchored at the bottom-left corner, like a speech bubble's tail (chats). */
    Bubble,
    /** Breath anchored at the floor, like a house settling (home). */
    Settle,
    /** Megaphone tilts and sends out sound waves (news). */
    Megaphone,
    /** Party popper wobbles and throws small confetti strokes (events). */
    Confetti,
    /** The top of the shop, its awning, flutters in the breeze (shops, directory). */
    Awning,
    /** Rocks on the swell (boats, ships). */
    Rock,
    /** A double heartbeat (health). */
    Heartbeat,
    /** Sways from the base like a fishing rod (fishing). */
    Sway,
    /** Every few seconds, a quick tool wiggle (repairs). */
    Wiggle,
    /** A flicker with sparks, like power coming back (power and water). */
    Flicker,
    /** Steam curls rise above it (food). */
    Steam,
    /** A light glint sweeps across it (government). */
    Glint,
    /** The three parts hop one after another (more, typing). */
    Dots,
}

/**
 * An icon that is gently alive even when nobody touches it.
 *
 * Motion runs on the shared [IdleClock] (≈30 fps, paused off screen and in the background) and is
 * applied while drawing, so it never recomposes. With "Remove animations" on, the plain icon is drawn.
 *
 * @param intensity 0..1+ scale of the movement (idle nav icons use less than the selected one).
 * @param accent colour for decorations such as sound waves and confetti (defaults to [tint]).
 */
@Composable
fun AnimatedIcon(
    icon: ImageVector,
    motion: IconMotion,
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    intensity: Float = 1f,
    accent: Color = tint,
) {
    val painter = rememberVectorPainter(icon)
    // Standing still, the icon shows its plain shape instead of stopping halfway through a move.
    val animate = motion != IconMotion.None && !LocalAmbientStill.current
    val time = if (animate) rememberIdleTime() else null
    // Each icon starts at its own point in the loop so rows of the same icon don't move in lockstep.
    val offset = remember { Random.nextFloat() * 7f }
    Spacer(
        modifier
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                    role = Role.Image
                }
            }
            .drawWithCache {
                val filter = ColorFilter.tint(tint)
                onDrawBehind {
                    if (time == null) drawIcon(painter, filter)
                    else drawMoving(painter, filter, motion, time.value + offset, intensity, accent)
                }
            },
    )
}

private fun DrawScope.drawIcon(painter: Painter, filter: ColorFilter, alpha: Float = 1f) {
    with(painter) { draw(size, alpha = alpha, colorFilter = filter) }
}

private fun deg(rad: Float) = rad * 180f / PI.toFloat()

private fun DrawScope.drawMoving(
    painter: Painter,
    filter: ColorFilter,
    motion: IconMotion,
    t: Float,
    a: Float,
    accent: Color,
) {
    val w = size.width
    val h = size.height
    val s = size.minDimension
    when (motion) {
        IconMotion.None -> drawIcon(painter, filter)

        IconMotion.Float -> translate(top = sin(t * 1.7f) * s * 0.06f * a) { drawIcon(painter, filter) }

        IconMotion.Breathe -> scale(1f + 0.045f * a * sin(t * 2.1f)) { drawIcon(painter, filter) }

        IconMotion.Bubble -> scale(1f + 0.06f * a * (0.5f + 0.5f * sin(t * 2.2f)), pivot = Offset(w * 0.12f, h * 0.9f)) {
            drawIcon(painter, filter)
        }

        IconMotion.Settle -> scale(1f, 1f + 0.05f * a * (0.5f + 0.5f * sin(t * 1.9f)), pivot = Offset(w / 2f, h * 0.95f)) {
            drawIcon(painter, filter)
        }

        IconMotion.Megaphone -> {
            rotate(sin(t * 2.4f) * 4f * a, pivot = Offset(w * 0.2f, h * 0.55f)) { drawIcon(painter, filter) }
            // Two sound waves leaving the bell, one after the other.
            repeat(2) { k ->
                val p = ((t * 0.7f + k * 0.5f) % 1f)
                val r = s * (0.16f + 0.24f * p)
                drawArc(
                    accent.copy(alpha = (1f - p) * 0.85f * a.coerceAtMost(1f)),
                    startAngle = -38f, sweepAngle = 76f, useCenter = false,
                    topLeft = Offset(w * 0.9f - r, h * 0.42f - r), size = Size(r * 2, r * 2),
                    style = Stroke(width = s * 0.075f, cap = StrokeCap.Round),
                )
            }
        }

        IconMotion.Confetti -> {
            rotate(sin(t * 1.8f) * 3.5f * a, pivot = Offset(w * 0.15f, h * 0.85f)) { drawIcon(painter, filter) }
            val origin = Offset(w * 0.66f, h * 0.34f)
            repeat(4) { i ->
                val p = ((t * 0.55f + i * 0.25f) % 1f)
                val ang = (-78f + i * 24f) * PI.toFloat() / 180f
                val d = s * (0.12f + 0.42f * p)
                val c = Offset(origin.x + cos(ang) * d, origin.y + sin(ang) * d)
                val alpha = (1f - p) * a.coerceAtMost(1f)
                if (i % 2 == 0) {
                    val l = s * 0.07f
                    drawLine(accent.copy(alpha = alpha), Offset(c.x - cos(ang) * l, c.y - sin(ang) * l), c, s * 0.06f, StrokeCap.Round)
                } else {
                    drawCircle(accent.copy(alpha = alpha), radius = s * 0.035f, center = c)
                }
            }
        }

        IconMotion.Awning -> {
            val split = h * 0.47f
            // Shop body stays put; the awning above it stretches a little, never shrinking, so no gap opens.
            clipRect(top = split) { drawIcon(painter, filter) }
            clipRect(bottom = split + 0.5f) {
                scale(1f + 0.015f * a * sin(t * 2.6f), 1f + 0.07f * a * (0.5f + 0.5f * sin(t * 2.6f)), pivot = Offset(w / 2f, h * 0.08f)) {
                    drawIcon(painter, filter)
                }
            }
        }

        IconMotion.Rock -> withTransform({
            translate(top = sin(t * 1.5f + 1f) * s * 0.03f * a)
            rotate(sin(t * 1.5f) * 5f * a, pivot = Offset(w / 2f, h * 0.9f))
        }) { drawIcon(painter, filter) }

        IconMotion.Heartbeat -> {
            val x = (t % 1.6f) / 1.6f
            val beat = exp(-((x - 0.08f) / 0.05f).let { it * it }) + 0.7f * exp(-((x - 0.28f) / 0.06f).let { it * it })
            scale(1f + 0.09f * a * beat) { drawIcon(painter, filter) }
        }

        IconMotion.Sway -> rotate(sin(t * 1.3f) * 6f * a, pivot = Offset(w * 0.25f, h * 0.92f)) { drawIcon(painter, filter) }

        IconMotion.Wiggle -> {
            val x = t % 3.2f
            val angle = if (x < 0.6f) sin(x * 25f) * (1f - x / 0.6f) * 11f * a else 0f
            rotate(angle) { drawIcon(painter, filter) }
        }

        IconMotion.Flicker -> {
            val x = t % 2.6f
            val flash = x < 0.22f
            val alpha = if (flash) 0.55f + 0.45f * abs(cos(x * 40f)) else 1f
            scale(if (flash) 1.05f else 1f) { drawIcon(painter, filter, alpha) }
            if (flash) {
                val k = x / 0.22f
                listOf(-30f, 200f).forEach { d ->
                    val ang = d * PI.toFloat() / 180f
                    val r1 = s * (0.42f + 0.1f * k)
                    val r2 = r1 + s * 0.1f
                    val c = Offset(w / 2f, h / 2f)
                    drawLine(
                        accent.copy(alpha = (1f - k) * a.coerceAtMost(1f)),
                        Offset(c.x + cos(ang) * r1, c.y + sin(ang) * r1), Offset(c.x + cos(ang) * r2, c.y + sin(ang) * r2),
                        s * 0.06f, StrokeCap.Round,
                    )
                }
            }
        }

        IconMotion.Steam -> {
            drawIcon(painter, filter)
            repeat(2) { i ->
                val p = ((t * 0.45f + i * 0.5f) % 1f)
                val baseX = w * (0.4f + i * 0.22f)
                val path = Path()
                val top = -s * 0.05f - s * 0.25f * p
                val length = s * 0.22f
                var y = top + length
                path.moveTo(baseX + sin(y / s * 18f + t * 3f) * s * 0.04f, y)
                while (y > top) {
                    y -= s * 0.03f
                    path.lineTo(baseX + sin(y / s * 18f + t * 3f) * s * 0.04f, y)
                }
                val fade = sin(p * PI.toFloat())
                drawPath(path, accent.copy(alpha = 0.7f * fade * a.coerceAtMost(1f)), style = Stroke(s * 0.05f, cap = StrokeCap.Round))
            }
        }

        IconMotion.Glint -> {
            // The glint only lands on the icon's own pixels (SrcAtop on a layer).
            val x = (t % 3.6f) / 1.1f
            drawContext.canvas.saveLayer(Rect(0f, 0f, w, h), Paint())
            drawIcon(painter, filter)
            if (x < 1f) {
                val cx = -w * 0.3f + x * w * 1.6f
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.75f * a.coerceAtMost(1f)), Color.Transparent),
                        start = Offset(cx - w * 0.25f, 0f), end = Offset(cx + w * 0.25f, h),
                    ),
                    blendMode = BlendMode.SrcAtop,
                )
            }
            drawContext.canvas.restore()
        }

        IconMotion.Dots -> repeat(3) { i ->
            val p = ((t * 1.1f - i * 0.18f) % 1.4f)
            val hop = if (p in 0f..0.45f) sin(p / 0.45f * PI.toFloat()) * s * 0.12f * a else 0f
            clipRect(left = w * i / 3f, right = w * (i + 1) / 3f) {
                translate(top = -hop) { drawIcon(painter, filter) }
            }
        }
    }
}

/** Accent for decorations drawn next to an icon: a lighter step of its tint. */
fun Color.decorAccent(): Color = lerp(this, Color.White, 0.15f)
