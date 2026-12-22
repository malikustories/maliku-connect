package com.minicoy.connect.ui.sea

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** The colours of one beach. Dry sand is the page itself, so the shore leaves those pixels clear. */
class ShorePalette(
    val wetSand: Int,
    val foam: Int,
    val foamShade: Int,
    val shallow: Int,
    val lagoon: Int,
    val mid: Int,
    val deep: Int,
    val crest: Int,
    /** Sun glints by day, glowing plankton by night. */
    val spark: Int,
    val night: Boolean,
)

/**
 * A pixel-art beach. Waves run up the sand quickly and slide back slowly, leaving wet sand and lacy
 * foam. On top of that rides a row of springs, one per pixel column, so a touch, a scroll or a
 * landing object sends a real ripple along the waterline.
 *
 * Rows are measured from the deep end. [render] draws the sea at the bottom of the buffer, or at the
 * top when [seaOnTop] is set (the login beach, where the sand below holds the form).
 */
class ShoreEngine(val w: Int, val h: Int, private val seaOnTop: Boolean = false) {
    /** How far up the calm waterline sits, in rows. */
    var level: Float = h * 0.5f
    /** Height of a normal wave, in rows. */
    var swell: Float = h * 0.19f
    /** Where [level] is heading; it eases there so screens can ask for a higher or lower tide. */
    var levelGoal: Float = Float.NaN

    var time = 0f
        private set
    private val rise = FloatArray(w)
    private val speed = FloatArray(w)
    private val wet = FloatArray(w)
    private val line = FloatArray(w)
    private val front0 = FloatArray(w)
    private val front1 = FloatArray(w)
    private var tide = 0f
    private var tideSpeed = 0f

    private class Ring(val x: Float, val y: Float, var age: Float)
    private val rings = ArrayList<Ring>()

    private class Drop(var x: Float, var y: Float, var vx: Float, var vy: Float)
    private val drops = ArrayList<Drop>()


    /** The waterline above the deep end at a column, after the last [step]. */
    fun lineAt(x: Int): Float = line[x.coerceIn(0, w - 1)]

    /** A touch at column [x] and [y] rows from the deep end. Harder touches throw more spray. */
    fun poke(x: Float, y: Float, power: Float = 1f) {
        val c = x.roundToInt().coerceIn(0, w - 1)
        val near = 1f - (abs(y - line[c]) / (h * 0.9f)).coerceIn(0f, 1f)
        val push = power * (0.35f + 0.65f * near)
        val reach = 4 + (power * 5f).toInt()
        for (i in max(0, c - reach)..minOf(w - 1, c + reach)) { val k = 1f - abs(i - c) / (reach + 1f); speed[i] += push.coerceAtMost(1.7f) * 26f * k * k * (3f - 2f * k) }
        if (y < line[c] + 2) {
            if (rings.size < 6) rings += Ring(x, y, 0f)
            repeat((5 * power).toInt().coerceIn(2, 12)) { k ->
                if (drops.size < 48) drops += Drop(x, y, (hash01(k, c, drops.size) - 0.5f) * 26f, 16f + hash01(c, k, 7) * 22f * power)
            }
        }
    }

    /** Pushes the whole tide up (positive) or down, for scrolls and screen changes. */
    fun surge(rowsPerSecond: Float) {
        tideSpeed = (tideSpeed + rowsPerSecond).coerceIn(-h * 1.6f, h * 1.6f)
    }

    /** Fills or drains the beach at once, e.g. when the splash hands over. */
    fun setTide(rows: Float) { tide = rows; tideSpeed = 0f }

    fun step(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0f, 0.066f)
        time += dt
        if (!levelGoal.isNaN()) level += (levelGoal - level) * minOf(1f, dt * 2.4f)
        tideSpeed += (-tide * 9f - tideSpeed * 3.2f) * dt
        tide += tideSpeed * dt
        // The spring row: each column pulls on its neighbours.
        repeat(2) {
            val d = dt / 2f
            for (i in 0 until w) {
                val l = rise[if (i == 0) 0 else i - 1]
                val r = rise[if (i == w - 1) w - 1 else i + 1]
                speed[i] += ((l + r - 2f * rise[i]) * 230f - rise[i] * 7f - speed[i] * 2.1f) * d
            }
            for (i in 0 until w) rise[i] = (rise[i] + speed[i] * d).coerceIn(-h * 0.4f, h * 0.4f)
        }
        for (x in 0 until w) {
            front0[x] = swash(x, 0)
            front1[x] = swash(x, 1)
            line[x] = level + tide + max(front0[x], front1[x]) + rise[x]
            wet[x] = max(wet[x] - dt * h * 0.028f, line[x])
        }
        var i = rings.size - 1
        while (i >= 0) { rings[i].age += dt; if (rings[i].age > 1.1f) rings.removeAt(i); i-- }
        i = drops.size - 1
        while (i >= 0) {
            val p = drops[i]
            p.vy -= 70f * dt; p.x += p.vx * dt; p.y += p.vy * dt
            if (p.vy < 0f && p.y < line[p.x.toInt().coerceIn(0, w - 1)] - 1f) drops.removeAt(i)
            i--
        }
    }

    /** One wave's reach at a column: quick up the sand, slow back down. */
    private fun swash(x: Int, i: Int): Float {
        val p = fract(time / 5.6f + i * 0.5f + 0.055f * sin(x * 0.045f + i * 2.1f))
        val s = if (p < 0.34f) { val q = p / 0.34f; 1f - (1f - q) * (1f - q) } else 1f - smooth((p - 0.34f) / 0.66f)
        val shape = 0.20f * sin(x * 0.085f + i * 1.9f + time * 0.22f) + 0.11f * sin(x * 0.21f - time * 0.45f + i)
        return swell * (s * 1.5f - 0.55f + shape)
    }

    fun render(buf: PixelBuffer, pal: ShorePalette) {
        val t = time
        val frame = (t * 7f).toInt()
        for (x in 0 until w) {
            val top = line[x]
            val wetTop = wet[x]
            val low = level + tide + minOf(front0[x], front1[x]) + rise[x]
            for (r in 0 until h) {
                val depth = top - r
                val color = when {
                    depth < 0f -> {
                        val left = wetTop - r
                        // Wet sand dries from its edge, pixel by pixel.
                        if (pal.wetSand != 0 && left > 0f && left / (h * 0.075f) > bayer(x, r)) {
                            val lace = left > 0.6f && hash01(x shr 1, r, (t * 0.35f).toInt()) > 0.972f
                            if (lace) pal.foamShade else pal.wetSand
                        } else 0
                    }
                    depth < 1f -> pal.foam
                    depth < 2.2f -> if (hash01(x / 3, 1, frame / 3) > 0.24f) pal.foam else pal.foamShade
                    else -> water(x, r, depth, low, t, frame, pal)
                }
                put(buf, x, r, color)
            }
        }
        rings.forEach { ring ->
            val radius = 2f + ring.age * 17f
            var a = 0f
            while (a < 2f * PI.toFloat()) {
                val rx = (ring.x + kotlin.math.cos(a) * radius).roundToInt()
                val ry = (ring.y + sin(a) * radius * 0.5f).roundToInt()
                if (rx in 0 until w && ry in 0 until h && ry < line[rx]) blend(buf, rx, ry, pal.crest, 0.9f * (1f - ring.age / 1.1f))
                a += 0.13f
            }
        }
        drops.forEach { put(buf, it.x.roundToInt(), it.y.roundToInt(), pal.foam) }
    }

    private fun water(x: Int, r: Int, depth: Float, low: Float, t: Float, frame: Int, pal: ShorePalette): Int {
        // Depth bands blend into each other with an ordered dither.
        val d = depth / h * 4.6f + (bayer(x, r) - 0.5f) * 0.55f
        var c = when {
            d < 0.42f -> pal.shallow
            d < 1.05f -> pal.lagoon
            d < 2.1f -> pal.mid
            else -> pal.deep
        }
        // The second wave's edge, still rolling in under the first.
        val gap = low - r
        if (gap in 0f..1.2f && hash01(x / 2, 9, frame / 4) > 0.3f) c = pal.foamShade
        // Lace: foam left behind the front breaks up as the wave slides back.
        if (depth < h * 0.16f) {
            val holes = sin(x * 0.55f + sin(r * 0.9f + t) * 1.4f) + sin(r * 1.1f - t * 0.8f + x * 0.21f)
            if (holes > 1.05f + depth / h * 5f) c = pal.foamShade
        }
        // Crest lines drifting towards the sand.
        val march = r * 0.30f - t * 0.75f + 0.8f * sin(x * 0.06f + t * 0.3f)
        if (depth > h * 0.14f && sin(march * 2.1f) > 0.955f && hash01(x / 5, (march / 3f).toInt(), 2) > 0.42f) c = pal.crest
        // Glints by day; by night plankton lights up where the water is stirred.
        val stir = if (pal.night) 0.985f - 0.035f * (abs(speed[x]) / 20f).coerceAtMost(1f) - (if (depth < h * 0.2f) 0.02f else 0f) else 0.994f
        if (hash01(x, r, frame / 3) > stir) c = pal.spark
        return c
    }

    private fun put(buf: PixelBuffer, x: Int, r: Int, color: Int) = buf.set(x, if (seaOnTop) r else h - 1 - r, color)
    private fun blend(buf: PixelBuffer, x: Int, r: Int, color: Int, a: Float) = buf.blend(x, if (seaOnTop) r else h - 1 - r, color, a)
}
