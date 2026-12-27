package com.minicoy.connect.ui.weather

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.minicoy.connect.ui.motion.Beat
import com.minicoy.connect.ui.motion.LocalAmbientStill
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** What the sky is doing, from the WMO weather code Open-Meteo reports. */
enum class Sky { Clear, Partly, Cloudy, Fog, Drizzle, Rain, HeavyRain, Storm }

fun skyFor(code: Int): Sky = when (code) {
    0, 1 -> Sky.Clear
    2 -> Sky.Partly
    3 -> Sky.Cloudy
    45, 48 -> Sky.Fog
    in 51..57 -> Sky.Drizzle
    61, 63, 66, 80, 81 -> Sky.Rain
    65, 67, 82 -> Sky.HeavyRain
    in 71..77, 85, 86 -> Sky.Rain
    in 95..99 -> Sky.Storm
    else -> Sky.Cloudy
}

fun conditionLabel(code: Int, isDay: Boolean): String = when (code) {
    0 -> if (isDay) "Sunny" else "Clear night"
    1 -> if (isDay) "Mostly sunny" else "Mostly clear"
    2 -> "Partly cloudy"
    3 -> "Overcast"
    45, 48 -> "Hazy"
    51 -> "Light drizzle"
    53, 56, 57 -> "Drizzle"
    55 -> "Heavy drizzle"
    61 -> "Light rain"
    63, 66 -> "Rain"
    65, 67 -> "Heavy rain"
    80 -> "Light showers"
    81 -> "Showers"
    82 -> "Heavy showers"
    in 71..77, 85, 86 -> "Wintry showers"
    95 -> "Thunderstorm"
    96, 99 -> "Thunderstorm, hail"
    else -> "Cloudy"
}

private class Palette(val c1: Color, val c2: Color, val c3: Color, val top: Color, val bot: Color)

private fun hex(v: Long) = Color(0xFF000000 or v)

// Sky palettes from the weather card, plus an overcast pair for Minicoy's grey monsoon days.
private val SunnyDay = Palette(hex(0x1b5cc0), hex(0x3f8ee0), hex(0x8cc4ee), hex(0xffffff), hex(0xc5d3e6))
private val ClearNight = Palette(hex(0x050817), hex(0x0e1734), hex(0x23305c), hex(0x4a5577), hex(0x1b2140))
private val OvercastDay = Palette(hex(0x3b5a86), hex(0x6888b0), hex(0xa3b8cf), hex(0xeef2f7), hex(0xa5b3c6))
private val OvercastNight = Palette(hex(0x0a1020), hex(0x172036), hex(0x2c3852), hex(0x56607c), hex(0x222a44))
private val RainyDay = Palette(hex(0x2b374c), hex(0x445369), hex(0x66758b), hex(0xb9c2cf), hex(0x6b778a))
private val RainyNight = Palette(hex(0x080b13), hex(0x131a28), hex(0x253045), hex(0x4c5669), hex(0x1c2231))
private val StormDay = Palette(hex(0x10121c), hex(0x1f2333), hex(0x362f4a), hex(0x5b6277), hex(0x23273a))
private val StormNight = Palette(hex(0x040509), hex(0x0c0e17), hex(0x1d182c), hex(0x363b4e), hex(0x12141d))

private fun paletteFor(sky: Sky, day: Boolean) = when (sky) {
    Sky.Clear, Sky.Partly -> if (day) SunnyDay else ClearNight
    Sky.Cloudy, Sky.Fog -> if (day) OvercastDay else OvercastNight
    Sky.Drizzle, Sky.Rain, Sky.HeavyRain -> if (day) RainyDay else RainyNight
    Sky.Storm -> if (day) StormDay else StormNight
}

/** The colour of the glow behind a weather card. */
fun skyGlow(sky: Sky, day: Boolean): Color = paletteFor(sky, day).c2

internal class Fx(val rain: Int, val wind: Float, val speed: Float, val lightning: Boolean)

internal fun fxFor(sky: Sky) = when (sky) {
    Sky.Drizzle -> Fx(80, -40f, 0.85f, false)
    Sky.Rain -> Fx(160, -80f, 1f, false)
    Sky.HeavyRain -> Fx(240, -140f, 1.15f, false)
    Sky.Storm -> Fx(300, -300f, 1.35f, true)
    else -> Fx(0, 0f, 1f, false)
}

private class Drop(var x: Float, var y: Float, val z: Float) {
    var alpha = 0f
    var dying = false
}

private class Splash(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float) { var life = 1f }
private class Ripple(val x: Float, val y: Float) { var life = 1f }
private class Bolt(val pts: List<Offset>, val branches: List<List<Offset>>) { var life = 1f; var a = 0f }

/**
 * Everything that moves: the clock, rain, splashes, ripples and lightning. Stepped once per frame,
 * like the requestAnimationFrame loop in the original card.
 */
class SkyEngine {
    var t = 0f
    internal var fx = Fx(0, 0f, 1f, false)
    var w = 0f; var h = 0f; var u = 1f
    var surface = Float.MAX_VALUE; var surfL = 0f; var surfR = 0f
    var sceneCoords: LayoutCoordinates? = null
    var lit = 0f
    private var wind = 0f
    private var nextBolt = 1f
    private val drops = ArrayList<Drop>()
    private val splashes = ArrayList<Splash>()
    private val ripples = ArrayList<Ripple>()
    private val bolts = ArrayList<Bolt>()
    private val rnd = Random(42)

    private fun Drop.len() = (10f + 20f * z) * u
    private fun Drop.vy() = (650f + 700f * z) * u

    fun step(dt: Float) {
        t += dt
        if (w <= 0f) return
        wind += (fx.wind * u - wind) * min(dt * 2f, 1f)
        // Same density as the 380×680 card, whatever our size
        val want = (fx.rain * h * 380f / (680f * w)).toInt()
        var alive = drops.count { !it.dying }
        if (want > alive) {
            val n = min(want - alive, ceil(want * dt * 1.8f).toInt())
            repeat(n) { drops.add(Drop(rnd.nextFloat() * (w + 160f * u) - 80f * u, rnd.nextFloat() * h, 0.35f + rnd.nextFloat() * 0.65f)) }
            alive += n
        }
        val it = drops.listIterator()
        while (it.hasNext()) {
            val p = it.next()
            if (fx.rain == 0) p.dying = true
            p.alpha = if (p.dying) p.alpha - dt * 2.5f else min(1f, p.alpha + dt * 2f)
            if (p.dying && p.alpha <= 0f) { it.remove(); continue }
            val vy = p.vy() * fx.speed
            val prevY = p.y
            p.y += vy * dt
            p.x += wind * p.z * dt
            var out = false
            if (p.z > 0.75f && prevY < surface && p.y >= surface && p.x > surfL + 12f * u && p.x < surfR - 12f * u) {
                splash(p.x, surface, p.z); out = true
            } else if (p.y - p.len() > h) out = true
            if (p.x < -80f * u) p.x += w + 160f * u else if (p.x > w + 80f * u) p.x -= w + 160f * u
            if (out) {
                if (p.dying || alive > want) { it.remove(); alive-- } else {
                    p.x = rnd.nextFloat() * (w + 160f * u) - 80f * u
                    p.y = -20f * u - rnd.nextFloat() * 60f * u
                }
            }
        }
        ripples.removeAll { r -> r.life -= dt * 3f; r.life <= 0f }
        splashes.removeAll { s ->
            s.vy += 900f * u * dt; s.x += s.vx * dt; s.y += s.vy * dt; s.life -= dt * 2.2f
            s.life <= 0f || s.y > surface + 1f
        }
        if (fx.lightning) {
            nextBolt -= dt
            if (nextBolt <= 0f) { bolts.add(makeBolt()); nextBolt = 2.2f + rnd.nextFloat() * 3f }
        }
        var l = 0f
        bolts.removeAll { b ->
            b.a = b.life * (0.55f + rnd.nextFloat() * 0.45f)
            l = max(l, b.a)
            b.life -= dt * 2.8f
            b.life <= 0f
        }
        lit = l
    }

    private fun splash(x: Float, y: Float, z: Float) {
        repeat(3 + rnd.nextInt(3)) {
            splashes.add(Splash(x, y, (rnd.nextFloat() - 0.5f) * 160f * u, -(90f + rnd.nextFloat() * 140f) * z * u, (0.9f + rnd.nextFloat() * 0.9f) * u))
        }
        ripples.add(Ripple(x, y))
    }

    private fun makeBolt(): Bolt {
        var x = w * (0.25f + rnd.nextFloat() * 0.5f)
        var y = min(270f * u, h * 0.22f)
        val end = if (surface < h) surface - 6f * u else h * 0.85f
        val pts = mutableListOf(Offset(x, y))
        val branches = mutableListOf<List<Offset>>()
        while (y < end) {
            y = min(y + (10f + rnd.nextFloat() * 18f) * u, end)
            x += (rnd.nextFloat() - 0.5f) * 34f * u
            pts.add(Offset(x, y))
            if (rnd.nextFloat() < 0.2f) {
                val dir = if (rnd.nextBoolean()) -1 else 1
                var bx = x; var by = y
                val b = mutableListOf(Offset(bx, by))
                repeat(3 + rnd.nextInt(4)) {
                    bx += dir * (6f + rnd.nextFloat() * 16f) * u
                    by += (8f + rnd.nextFloat() * 14f) * u
                    b.add(Offset(bx, by))
                }
                branches.add(b)
            }
        }
        return Bolt(pts, branches)
    }

    /** The effects layer: drawn above the card's text and glass panel. */
    fun drawFx(d: DrawScope) = with(d) {
        drops.forEach { p ->
            val vy = p.vy() * fx.speed
            val glass = if (p.y > surface && p.x > surfL && p.x < surfR) 0.55f else 1f
            val dx = (wind * p.z) / vy * p.len()
            drawLine(
                Color(0.84f, 0.89f, 1f, ((0.15f + 0.5f * p.z) * p.alpha * glass).coerceIn(0f, 1f)),
                Offset(p.x, p.y), Offset(p.x - dx, p.y - p.len()), (0.6f + 0.9f * p.z) * u,
            )
        }
        ripples.forEach { r ->
            val sz = ((1f - r.life) * 9f + 2f) * u
            drawOval(
                Color(0.92f, 0.95f, 1f, r.life * 0.7f),
                topLeft = Offset(r.x - sz, r.y - sz * 0.3f), size = Size(sz * 2, sz * 0.6f), style = Stroke(1f * u),
            )
        }
        splashes.forEach { s -> drawCircle(Color(0.92f, 0.95f, 1f, (s.life * 0.95f).coerceIn(0f, 1f)), s.r, Offset(s.x, s.y)) }
        bolts.forEach { b ->
            fun stroke(pts: List<Offset>, width: Float, alpha: Float) {
                val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                // Glow passes stand in for the canvas shadowBlur
                drawPath(path, Color(0.67f, 0.76f, 1f, alpha * 0.18f), style = Stroke(width * 5f, cap = StrokeCap.Round))
                drawPath(path, Color(0.67f, 0.76f, 1f, alpha * 0.35f), style = Stroke(width * 2.4f, cap = StrokeCap.Round))
                drawPath(path, Color(0.92f, 0.94f, 1f, alpha), style = Stroke(width, cap = StrokeCap.Round))
            }
            stroke(b.pts, 2.6f * u, b.a)
            b.branches.forEach { stroke(it, 1.2f * u, b.a * 0.7f) }
        }
        if (lit > 0.01f) drawRect(
            Brush.radialGradient(
                0f to Color(0.86f, 0.9f, 1f, 0.9f), 0.6f to Color(0.63f, 0.7f, 1f, 0.3f), 1f to Color.Transparent,
                center = Offset(w / 2, h * 0.3f), radius = max(w, h) * 0.8f,
            ),
            alpha = lit * 0.45f,
        )
    }
}

// ---------------------------------------------------------------------------- layout

private class CloudSpot(val x: Float, val y: Float, val w: Float, val period: Float, val reverse: Boolean, val enterDx: Float, val mirror: Boolean)

private class SceneLayout(val sun: Offset, val sunR: Float, val moon: Offset, val moonR: Float, val c1: CloudSpot, val c2: CloudSpot, val c3: CloudSpot, val tall: Boolean)

private fun layoutFor(w: Float, h: Float): SceneLayout {
    val u = w / 380f
    return if (h / w >= 1.1f) SceneLayout(
        sun = Offset(284f * u, 116f * u), sunR = 50f * u,
        moon = Offset(282f * u, 116f * u), moonR = 38f * u,
        c1 = CloudSpot(-60f * u, 236f * u, 290f * u, 11f, false, -60f * u, false),
        c2 = CloudSpot(210f * u, 118f * u, 210f * u, 14f, true, 60f * u, false),
        c3 = CloudSpot(220f * u, 300f * u, 180f * u, 12f, false, 60f * u, true),
        tall = true,
    ) else SceneLayout(
        sun = Offset(296f * u, 74f * u), sunR = 40f * u,
        moon = Offset(296f * u, 74f * u), moonR = 30f * u,
        c1 = CloudSpot(-50f * u, 112f * u, 230f * u, 11f, false, -60f * u, false),
        // Kept clear of the date above it and the weather in words to its left.
        c2 = CloudSpot(282f * u, 54f * u, 150f * u, 14f, true, 60f * u, false),
        c3 = CloudSpot(236f * u, 126f * u, 150f * u, 12f, false, 60f * u, true),
        tall = false,
    )
}

private val stars = Random(7).let { r ->
    List(70) { floatArrayOf(r.nextFloat(), r.nextFloat(), if (r.nextFloat() < 0.15f) 2.2f else 1f + r.nextFloat(), 0.4f + r.nextFloat() * 0.6f, r.nextFloat() * 3f, 2f + r.nextFloat() * 3f) }
}

// ---------------------------------------------------------------------------- composable

/**
 * The animated sky from the weather card. [content] is laid out over the sky and under the rain;
 * give the glass panel the `surface` modifier so close drops splash on its top edge.
 */
@Composable
fun SkyScene(
    sky: Sky,
    isDay: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(surface: Modifier) -> Unit,
) {
    val engine = remember { SkyEngine() }
    engine.fx = fxFor(sky)
    val still = LocalAmbientStill.current
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        val beat = Beat()
        var last = 0L
        while (true) beat.next { now ->
            val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            engine.step(dt)
            frame.longValue = now
        }
    }

    val pal = paletteFor(sky, isDay)
    val slow = tween<Color>(1200)
    val c1 by animateColorAsState(pal.c1, slow, label = "c1")
    val c2 by animateColorAsState(pal.c2, slow, label = "c2")
    val c3 by animateColorAsState(pal.c3, slow, label = "c3")
    val cTop by animateColorAsState(pal.top, slow, label = "ctop")
    val cBot by animateColorAsState(pal.bot, slow, label = "cbot")

    val clear = sky == Sky.Clear || sky == Sky.Partly
    val wet = sky in listOf(Sky.Drizzle, Sky.Rain, Sky.HeavyRain, Sky.Storm)
    fun f(ms: Int) = tween<Float>(ms)
    val sunVis by animateFloatAsState(if (wet) 0f else if (clear) 1f else 0.55f, f(1200), label = "sun")
    val sunDrop by animateFloatAsState(if (wet) 1f else 0f, f(1400), label = "sunDrop")
    val sunDim by animateFloatAsState(if (!clear && !wet) 1f else 0f, f(1200), label = "sunDim")
    val sunlight by animateFloatAsState(if (clear) 1f else 0f, f(1200), label = "sunlight")
    val starsVis by animateFloatAsState(if (!isDay && clear) 1f else 0f, f(1200), label = "stars")
    val c1Vis by animateFloatAsState(if (sky == Sky.Clear) 0f else if (sky == Sky.Partly) 0.85f else 1f, f(1500), label = "c1v")
    val c2Vis by animateFloatAsState(if (sky == Sky.Clear) 0.95f else 1f, f(1500), label = "c2v")
    val c3Vis by animateFloatAsState(if (clear) 0f else 0.8f, f(1500), label = "c3v")
    val fog by animateFloatAsState(if (sky == Sky.Fog) 1f else 0f, f(1200), label = "fog")
    val day by animateFloatAsState(if (isDay) 1f else 0f, f(1200), label = "day")

    Box(modifier.onGloballyPositioned { engine.sceneCoords = it }) {
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue // redraw every frame
            engine.w = size.width; engine.h = size.height; engine.u = size.width / 380f
            val t = engine.t
            val u = engine.u
            val lay = layoutFor(size.width, size.height)
            drawRect(Brush.verticalGradient(0f to c1, 0.55f to c2, 1f to c3))
            // Warm sky glow
            if (sunlight > 0.01f) drawRect(
                Brush.radialGradient(
                    if (day > 0.5f) listOf(Color(1f, 0.99f, 0.92f, 0.75f), Color(1f, 0.93f, 0.75f, 0.25f), Color.Transparent)
                    else listOf(Color(0.63f, 0.7f, 1f, 0.22f), Color.Transparent, Color.Transparent),
                    center = Offset(size.width * 0.76f, size.height * 0.17f), radius = size.maxDimension * 0.55f,
                ),
                alpha = sunlight,
            )
            if (starsVis > 0.01f) drawStars(t, starsVis, u)
            if (day > 0.01f) drawSun(lay, t, sunVis * day, sunDrop, sunDim, u, sunlight)
            if (day < 0.99f) drawMoon(lay, t, sunVis * (1f - day), sunDrop, u)
            val lit = engine.lit
            drawCloud(lay.c2, t, c2Vis, cTop, cBot, lit)
            drawCloud(lay.c3, t, c3Vis, cTop, cBot, lit)
            drawCloud(lay.c1, t, c1Vis, cTop, cBot, lit)
            if (fog > 0.01f) drawRect(
                Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.White.copy(alpha = 0.22f)),
                alpha = fog,
            )
        }
        val surface = Modifier.onGloballyPositioned { c ->
            val sc = engine.sceneCoords ?: return@onGloballyPositioned
            if (sc.isAttached && c.isAttached) {
                val r = sc.localBoundingBoxOf(c, clipBounds = false)
                engine.surface = r.top; engine.surfL = r.left; engine.surfR = r.right
            }
        }
        content(surface)
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue
            engine.drawFx(this)
        }
    }
}

// ---------------------------------------------------------------------------- painters

private fun DrawScope.drawSun(lay: SceneLayout, t: Float, vis: Float, drop: Float, dim: Float, u: Float, flare: Float) {
    if (vis <= 0.01f) return
    val c = Offset(lay.sun.x, lay.sun.y - 40f * u * drop)
    val s = 1f - 0.3f * drop - 0.2f * dim
    val r = lay.sunR * s
    // Soft halos (box-shadow 60px / 160px)
    drawCircle(Brush.radialGradient(listOf(Color(1f, 0.98f, 0.9f, 0.55f * vis), Color.Transparent), c, r * 2.6f), r * 2.6f, c)
    drawCircle(Brush.radialGradient(listOf(Color(1f, 0.88f, 0.63f, 0.22f * vis), Color.Transparent), c, r * 5f), r * 5f, c)
    // Light rays: two counter-rotating fans fading outwards
    if (dim < 0.99f) {
        val rayVis = vis * (1f - dim)
        rays(c, r * 3.2f, 33, 0.6f, t * 3f, Color.White.copy(alpha = 0.5f * rayVis))
        rays(c, r * 1.8f, 16, 1.4f, -t * 2.25f + 5f, Color(1f, 0.96f, 0.86f, 0.35f * rayVis))
    }
    // Breathing glow
    val pulse = 1f + 0.06f * (1f - cos(t * 2f * PI.toFloat() / 5f))
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.6f * vis), Color.Transparent), c, r * 1.6f * pulse), r * 1.6f * pulse, c)
    // Disc
    drawCircle(
        Brush.radialGradient(
            0f to Color.White, 0.31f to Color.White, 0.42f to Color(1f, 0.99f, 0.95f),
            0.57f to Color(1f, 0.96f, 0.82f, 0.85f), 0.78f to Color(1f, 0.89f, 0.63f, 0.35f), 1f to Color.Transparent,
            center = c, radius = r * 1.414f,
        ),
        r * 1.414f, c, alpha = vis,
    )
    // Lens flare down the card (tall card, clear day only)
    if (lay.tall && flare > 0.01f && drop < 0.01f) {
        val a = flare * vis * (1f - dim)
        fun spot(x: Float, y: Float, d: Float, col: Color, ring: Boolean = false) {
            val o = Offset(x * u, y * u); val rr = d * u / 2
            if (ring) drawCircle(col.copy(alpha = col.alpha * a), rr * 0.85f, o, style = Stroke(rr * 0.3f))
            else drawCircle(Brush.radialGradient(listOf(col.copy(alpha = col.alpha * a), Color.Transparent), o, rr), rr, o)
        }
        spot(236f, 196f, 16f, Color(1f, 0.86f, 0.63f, 0.5f))
        spot(196f, 258f, 44f, Color(0.55f, 0.86f, 1f, 0.18f), ring = true)
        spot(150f, 330f, 26f, Color(0.67f, 1f, 0.78f, 0.12f))
        spot(96f, 412f, 70f, Color(0.75f, 0.63f, 1f, 0.14f))
    }
}

private fun DrawScope.rays(c: Offset, radius: Float, count: Int, widthDeg: Float, rotDeg: Float, color: Color) {
    val brush = Brush.radialGradient(
        0.08f to color, 0.35f to color.copy(alpha = color.alpha * 0.35f), 0.8f to Color.Transparent,
        center = c, radius = radius,
    )
    val step = 360f / count
    rotate(rotDeg, c) {
        for (i in 0 until count) {
            val a0 = Math.toRadians((i * step).toDouble()); val a1 = Math.toRadians((i * step + widthDeg).toDouble())
            val p = Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x + radius * cos(a0).toFloat(), c.y + radius * sin(a0).toFloat())
                lineTo(c.x + radius * cos(a1).toFloat(), c.y + radius * sin(a1).toFloat())
                close()
            }
            drawPath(p, brush)
        }
    }
}

private fun DrawScope.drawMoon(lay: SceneLayout, t: Float, vis: Float, drop: Float, u: Float) {
    if (vis <= 0.01f) return
    val r = lay.moonR * (1f - 0.3f * drop)
    val c = Offset(lay.moon.x, lay.moon.y - 40f * u * drop)
    drawCircle(Brush.radialGradient(listOf(Color(0.51f, 0.6f, 1f, 0.15f * vis), Color.Transparent), c, r * 4.5f), r * 4.5f, c)
    drawCircle(Brush.radialGradient(listOf(Color(0.78f, 0.84f, 1f, 0.35f * vis), Color.Transparent), c, r * 2f), r * 2f, c)
    val pulse = 1f + 0.06f * (1f - cos(t * 2f * PI.toFloat() / 5f))
    drawCircle(Brush.radialGradient(listOf(Color(0.75f, 0.8f, 1f, 0.3f * vis), Color.Transparent), c, r * 2.1f * pulse), r * 2.1f * pulse, c)
    val d = r * 2
    val tl = Offset(c.x - r, c.y - r)
    drawCircle(
        Brush.radialGradient(
            0f to Color(0.98f, 0.99f, 1f), 0.55f to Color(0.89f, 0.91f, 0.95f), 1f to Color(0.73f, 0.76f, 0.82f),
            center = Offset(tl.x + d * 0.38f, tl.y + d * 0.34f), radius = d * 0.8f,
        ),
        r, c, alpha = vis,
    )
    listOf(floatArrayOf(0.34f, 0.40f, 0.085f, 0.4f), floatArrayOf(0.62f, 0.60f, 0.11f, 0.35f), floatArrayOf(0.60f, 0.28f, 0.055f, 0.3f), floatArrayOf(0.36f, 0.72f, 0.05f, 0.28f))
        .forEach { (x, y, rr, a) -> drawCircle(Color(0.55f, 0.59f, 0.69f, a * vis), rr * d, Offset(tl.x + x * d, tl.y + y * d)) }
    // Shaded lower-right limb
    drawCircle(
        Brush.radialGradient(listOf(Color.Transparent, Color(0.2f, 0.24f, 0.37f, 0.4f * vis)), Offset(tl.x + d * 0.3f, tl.y + d * 0.3f), d * 0.85f),
        r, c,
    )
}

private fun DrawScope.drawStars(t: Float, vis: Float, u: Float) {
    val w = size.width; val h = size.height * 0.65f
    stars.forEach { st ->
        val x = st[0]; val y = st[1]; val sz = st[2]; val o = st[3]; val delay = st[4]; val dur = st[5]
        val k = (1f - cos(2f * PI.toFloat() * (t + delay) / dur)) / 2f
        val a = o + (0.15f - o) * k
        drawCircle(Color.White.copy(alpha = (a * vis).coerceIn(0f, 1f)), sz * u / 2f, Offset(x * w, y * h))
    }
    // Shooting star: every 7 s, after 2 s
    if (t > 2f) {
        val p = ((t - 2f) % 7f) / 7f
        if (p < 0.1f) {
            val a = if (p < 0.03f) p / 0.03f else 1f - (p - 0.03f) / 0.07f
            val e = (p / 0.1f).let { it * it }
            val head = Offset((60f - 160f * e) * u, (40f + 75f * e) * u)
            val ang = Math.toRadians(-25.0)
            val tail = Offset(head.x + 90f * u * cos(ang).toFloat(), head.y + 90f * u * sin(ang).toFloat())
            drawLine(
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.9f * a * vis), Color.Transparent), head, tail),
                head, tail, 1.5f * u, StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawCloud(spot: CloudSpot, t: Float, vis: Float, top: Color, bot: Color, lit: Float) {
    val drift = 26f * (spot.w / 290f).coerceAtLeast(0.6f) * (1f - cos(PI.toFloat() * t / spot.period)) / 2f * if (spot.reverse) -1f else 1f
    val x = spot.x + (1f - vis.coerceAtMost(1f)) * spot.enterDx + drift
    val cw = spot.w; val ch = cw / 2.2f
    if (vis <= 0.01f) return
    val lt = lerp(top, Color.White, lit * 0.55f); val lb = lerp(bot, Color.White, lit * 0.55f)
    translate(x, spot.y) {
        scale(if (spot.mirror) -1f else 1f, 1f, Offset(cw / 2, ch / 2)) {
            // Soft glow under the cloud
            drawOval(
                Brush.radialGradient(listOf(lt.copy(alpha = 0.22f * vis), Color.Transparent), Offset(cw / 2, ch * 0.6f), cw * 0.6f),
                topLeft = Offset(-cw * 0.06f, ch * 0.1f), size = Size(cw * 1.12f, ch * 0.96f),
            )
            // Flat shaded base
            drawOval(lerp(lb, Color.Black, 0.08f).copy(alpha = vis), Offset(cw * 0.07f, ch * 0.64f), Size(cw * 0.86f, ch * 0.34f))
            // Puffs: lit on top, shaded below
            listOf(floatArrayOf(0.04f, 0.08f, 0.30f), floatArrayOf(0.21f, 0.16f, 0.38f), floatArrayOf(0.46f, 0.10f, 0.33f), floatArrayOf(0.66f, 0.06f, 0.26f), floatArrayOf(0.36f, 0.36f, 0.27f))
                .forEach { (l, b, wd) ->
                    val dd = wd * cw; val rr = dd / 2
                    val cx = l * cw + rr; val cy = ch - b * ch - rr
                    drawCircle(
                        Brush.radialGradient(
                            0.28f to lt.copy(alpha = vis), 0.88f to lb.copy(alpha = vis), 1f to lb.copy(alpha = vis * 0.9f),
                            center = Offset(cx - dd * 0.08f, cy - dd * 0.2f), radius = dd * 0.78f,
                        ),
                        rr, Offset(cx, cy),
                    )
                }
        }
    }
}
