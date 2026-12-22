package com.minicoy.connect.ui.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val White = Color(0xFFFDFDF9)
private val Red = Color(0xFFEE5A44)
private val Gold = Color(0xFFFFC94D)
private val Teal = Color(0xFF1FA9B8)
private val Ink = Color(0xFF17394E)

/**
 * Draws a beach toy of radius [r], turned by [angle] radians. The light always comes from the upper
 * left, however the toy has rolled. [night] cools it down.
 */
fun DrawScope.drawToy(kind: ToyKind, at: Offset, r: Float, angle: Float, night: Boolean = false) {
    rotate(angle * 180f / PI.toFloat(), at) {
        when (kind) {
            ToyKind.Ball -> {
                val box = Rect(at, r)
                val cols = listOf(Red, White, Gold, White, Teal, White)
                val round = Path().apply { addOval(box) }
                clipPath(round) {
                    // Panels curve in to a cap that sits a little off centre, so it reads as a ball.
                    val cap = at + Offset(r * 0.18f, -r * 0.22f)
                    repeat(6) { i ->
                        val a0 = i * PI.toFloat() / 3f; val a1 = a0 + PI.toFloat() / 3f; val am = (a0 + a1) / 2f
                        val p = Path().apply {
                            moveTo(cap.x, cap.y)
                            quadraticTo(at.x + cos(a0 + 0.35f) * r * 0.7f, at.y + sin(a0 + 0.35f) * r * 0.7f, at.x + cos(a0) * r * 1.05f, at.y + sin(a0) * r * 1.05f)
                            lineTo(at.x + cos(am) * r * 1.4f, at.y + sin(am) * r * 1.4f)
                            lineTo(at.x + cos(a1) * r * 1.05f, at.y + sin(a1) * r * 1.05f)
                            quadraticTo(at.x + cos(a1 + 0.35f) * r * 0.7f, at.y + sin(a1 + 0.35f) * r * 0.7f, cap.x, cap.y)
                            close()
                        }
                        drawPath(p, cols[i])
                    }
                    drawCircle(White, r * 0.17f, cap)
                }
            }
            ToyKind.Coconut -> {
                drawCircle(Color(0xFF80532F), r, at)
                val round = Path().apply { addOval(Rect(at, r)) }
                clipPath(round) {
                    repeat(9) { i ->
                        val x = at.x - r + r * 2f * (i + 0.5f) / 9f
                        val bend = (x - at.x) * 0.5f
                        val hair = Path().apply { moveTo(at.x + (x - at.x) * 0.2f, at.y - r); quadraticTo(x + bend, at.y, at.x + (x - at.x) * 0.2f, at.y + r) }
                        drawPath(hair, Color(0xFFA57A4E), alpha = 0.55f, style = Stroke(r * 0.06f, cap = StrokeCap.Round))
                    }
                }
                listOf(Offset(-0.26f, -0.42f), Offset(0.26f, -0.42f), Offset(0f, -0.05f)).forEach { drawCircle(Color(0xFF3A2212), r * 0.13f, at + it * r) }
            }
            ToyKind.Buoy -> {
                val w = r * 0.56f
                drawCircle(White, r - w / 2f, at, style = Stroke(w))
                repeat(4) { i -> drawArc(Red, i * 90f + 22f, 46f, false, at - Offset(r - w / 2f, r - w / 2f), Size(2 * r - w, 2 * r - w), style = Stroke(w)) }
                drawCircle(Ink.copy(alpha = 0.18f), r, at, style = Stroke(r * 0.05f)); drawCircle(Ink.copy(alpha = 0.18f), r - w, at, style = Stroke(r * 0.05f))
                repeat(4) { i -> val a = i * PI.toFloat() / 2f + 0.02f; drawArc(Color(0xFFE9D9B0), i * 90f + 74f, 32f, false, at - Offset(r * 1.02f, r * 1.02f), Size(r * 2.04f, r * 2.04f), style = Stroke(r * 0.09f, cap = StrokeCap.Round)); drawCircle(Color(0xFFE9D9B0), r * 0.05f, at + Offset(cos(a), sin(a)) * r) }
            }
            ToyKind.Star -> {
                val star = Path().apply {
                    repeat(5) { i ->
                        val a = i * 2f * PI.toFloat() / 5f - PI.toFloat() / 2f
                        val tip = at + Offset(cos(a), sin(a)) * (r * 1.12f)
                        val dipA = a + PI.toFloat() / 5f
                        val dip = at + Offset(cos(dipA), sin(dipA)) * (r * 0.50f)
                        val before = at + Offset(cos(a - PI.toFloat() / 5f), sin(a - PI.toFloat() / 5f)) * (r * 0.50f)
                        if (i == 0) moveTo(before.x, before.y)
                        val n = Offset(-sin(a), cos(a)) * (r * 0.17f)
                        lineTo((tip - n).x, (tip - n).y); quadraticTo((tip + Offset(cos(a), sin(a)) * (r * 0.14f)).x, (tip + Offset(cos(a), sin(a)) * (r * 0.14f)).y, (tip + n).x, (tip + n).y); lineTo(dip.x, dip.y)
                    }
                    close()
                }
                drawPath(star, Color(0xFFF4823F)); drawPath(star, Color(0xFFF4823F), style = Stroke(r * 0.22f, join = StrokeJoin.Round))
                repeat(5) { i -> val a = i * 2f * PI.toFloat() / 5f - PI.toFloat() / 2f; repeat(4) { k -> drawCircle(Color(0xFFFFD3A3), r * (0.085f - k * 0.012f), at + Offset(cos(a), sin(a)) * (r * (0.24f + k * 0.23f))) } }
                drawCircle(Color(0xFFFFD3A3), r * 0.10f, at)
            }
            ToyKind.Shell -> {
                val hinge = at + Offset(0f, r * 0.82f)
                val ribs = 7
                val fan = Path().apply {
                    moveTo(hinge.x - r * 0.24f, hinge.y)
                    for (i in 0..ribs) { val a = -PI.toFloat() / 2f + (-1.02f + 2.04f * i / ribs); val e = hinge + Offset(cos(a), sin(a)) * (r * 1.72f); if (i == 0) lineTo(e.x, e.y) else { val am = a - 1.02f / ribs; val c = hinge + Offset(cos(am), sin(am)) * (r * 1.95f); quadraticTo(c.x, c.y, e.x, e.y) } }
                    lineTo(hinge.x + r * 0.24f, hinge.y); close()
                }
                drawPath(fan, Brush.radialGradient(listOf(Color(0xFFF08E7D), Color(0xFFFBC9B8), Color(0xFFFFF0E6)), hinge, r * 1.9f))
                for (i in 0..ribs) { val a = -PI.toFloat() / 2f + (-1.02f + 2.04f * i / ribs); drawLine(Color(0xFFE48672), hinge, hinge + Offset(cos(a), sin(a)) * (r * 1.66f), r * 0.055f, StrokeCap.Round, alpha = 0.75f) }
                drawRoundRect(Color(0xFFE48672), hinge + Offset(-r * 0.36f, -r * 0.10f), Size(r * 0.72f, r * 0.26f), androidx.compose.ui.geometry.CornerRadius(r * 0.12f))
            }
            ToyKind.Turtle -> {
                val skin = Color(0xFF9AD67F)
                listOf(Offset(0.52f, -0.62f) to -38f, Offset(0.52f, 0.62f) to 38f, Offset(-0.60f, -0.52f) to 30f, Offset(-0.60f, 0.52f) to -30f).forEach { (o, d) -> val c = at + o * r; rotate(d, c) { drawOval(skin, c - Offset(r * 0.36f, r * 0.19f), Size(r * 0.72f, r * 0.38f)) } }
                drawCircle(skin, r * 0.29f, at + Offset(r * 0.98f, 0f)); for (s in listOf(-1f, 1f)) drawCircle(Ink, r * 0.05f, at + Offset(r * 1.08f, s * r * 0.13f))
                drawOval(Color(0xFF2F8A5B), at - Offset(r * 0.84f, r * 0.70f), Size(r * 1.68f, r * 1.40f))
                drawOval(Color(0xFF55B67A), at - Offset(r * 0.70f, r * 0.57f), Size(r * 1.40f, r * 1.14f))
                val hex = Path().apply { repeat(6) { i -> val a = i * PI.toFloat() / 3f; val p = at + Offset(cos(a) * r * 0.32f, sin(a) * r * 0.28f); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
                drawPath(hex, Color(0xFF2F8A5B), style = Stroke(r * 0.07f, join = StrokeJoin.Round))
                repeat(6) { i -> val a = i * PI.toFloat() / 3f; drawLine(Color(0xFF2F8A5B), at + Offset(cos(a) * r * 0.32f, sin(a) * r * 0.28f), at + Offset(cos(a) * r * 0.70f, sin(a) * r * 0.57f), r * 0.07f, StrokeCap.Round) }
            }
        }
    }
    // Shine and shade, fixed to the world rather than the toy.
    if (kind == ToyKind.Ball || kind == ToyKind.Coconut) {
        drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0x55082C40)), at + Offset(-r * 0.35f, -r * 0.40f), r * 1.75f), r, at)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = if (kind == ToyKind.Ball) 0.75f else 0.28f), Color.Transparent), at + Offset(-r * 0.40f, -r * 0.46f), r * 0.42f), r * 0.42f, at + Offset(-r * 0.40f, -r * 0.46f))
    }
    if (night) drawCircle(Color(0x660A1C38), r * 1.0f, at, blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop)
}
