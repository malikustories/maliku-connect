package com.minicoy.connect.ui.three

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

private const val White = 0xFBFAF4
private const val SandHi = 0xFBE7BC
private const val SandLo = 0xEFD092
private const val Grass = 0x7CC463
private const val GrassHi = 0x9AD66F
private const val Leaf = 0x2FA05A
private const val Bark = 0xA87B50
private const val Timber = 0xB27B48
private const val TimberDark = 0x80522E
private const val Navy = 0x17394E
private const val Coral = 0xEE6A4D
private const val Gold = 0xFFC94D
private const val Lamp = 0xFFE59A
private const val Aqua = 0x4FD3CE

private fun clamp01(v: Float) = v.coerceIn(0f, 1f)
private fun ease(v: Float) = clamp01(v).let { it * it * (3f - 2f * it) }

/**
 * Minicoy: the long crescent around its lagoon, the white lighthouse at the southern end, coconut
 * palms, and eleven houses whose roofs carry the eleven villages' colours. One unit is a few steps;
 * the island is about 40 across and stands in the sea at height 0.
 */
object MinicoyIsland {
    const val SIZE = 48f
    private const val MID = 20f
    private const val RING = 13.2f

    /** How far inside the beach a point is (negative: out at sea). */
    fun edge(x: Float, z: Float): Float {
        val dx = x + 5.5f; val r = sqrt(dx * dx + z * z); val a = atan2(z, dx)
        val along = abs(a) / 1.95f
        val half = 4.9f * (1f - along * along * 0.55f) + 0.42f * sin(a * 5f) + 0.25f * sin(a * 11f + 1f)
        val ends = if (along > 0.96f) (along - 0.96f) * 21f else 0f
        return half - abs(r - RING) - ends
    }

    fun height(x: Float, z: Float): Float {
        val e = edge(x, z)
        val beach = if (e < 0f) e * 0.30f else e.coerceAtMost(1.7f) * 0.26f
        return beach + 0.62f * ease((e - 1.5f) / 1.3f) + 0.16f * ease((e - 2.4f) / 2f) * (1f + sin(x * 0.7f + 1f) * cos(z * 0.6f))
    }

    private fun ring(a: Float, r: Float = RING) = V3(-5.5f + r * cos(a), 0f, r * sin(a)).let { V3(it.x, height(it.x, it.z), it.z) }

    val lighthouse: V3 = ring(1.62f, 13.0f)
    const val LAMP_HEIGHT = 10.1f

    private val palms = listOf(-1.84f to 12.7f, -1.24f to 15.9f, -0.93f to 10.7f, -0.62f to 16.6f, -0.20f to 17.0f, 0.10f to 10.2f, 0.36f to 16.8f, 0.80f to 16.2f, 1.04f to 10.9f, 1.36f to 15.2f)
    private val houses = List(11) { i -> (-1.60f + i * 0.284f) to (if (i % 2 == 0) 12.0f else 14.6f) }

    /** Ground shade: sun shadows of trees, houses and the tower, worked out once while building. */
    private fun shadow(x: Float, z: Float): Float {
        var s = 0f
        fun spot(cx: Float, cz: Float, h: Float, r: Float, k: Float) {
            val dx = x - (cx - 0.62f * h); val dz = z - (cz - 0.46f * h)
            s = max(s, k * ease(1.25f - sqrt(dx * dx + dz * dz) / r))
        }
        palms.forEachIndexed { i, (a, r) -> val p = ring(a, r); spot(p.x, p.z, 4f + i % 3, 2.5f, 0.42f); spot(p.x, p.z, 0.4f, 0.8f, 0.35f) }
        houses.forEach { (a, r) -> val p = ring(a, r); spot(p.x, p.z, 0.9f, 1.7f, 0.5f) }
        for (k in 0..5) spot(lighthouse.x, lighthouse.z, k * 1.5f, 1.7f, 0.42f)
        return s
    }

    fun build(roofs: IntArray): Mesh = MeshBuilder().apply {
        terrain()
        tower()
        houses.forEachIndexed { i, (a, r) -> val p = ring(a, r); at(p.x, p.y, p.z, turn = -a + (if (i % 3 == 0) 0.25f else -0.18f), scale = 1f) { plain { house(roofs[i % roofs.size]) } } }
        palms.forEachIndexed { i, (a, r) -> val p = ring(a, r); at(p.x, p.y - 0.1f, p.z, turn = i * 1.7f, scale = 0.92f + (i % 3) * 0.13f) { palm(4.0f + (i % 3) * 0.7f, i) } }
        // The jetty reaching into the lagoon.
        color(Timber)
        plain { for (i in 0..8) box(-0.6f + i * 0.72f, 0.5f, 0.4f, 0.62f, 0.14f, 1.5f, 0.2f) }
        color(TimberDark)
        for (i in 0..3) for (s in listOf(-0.6f, 0.6f)) tube(listOf(V3(-0.5f + i * 1.9f, -0.4f, 0.4f + s), V3(-0.5f + i * 1.9f, 0.85f, 0.4f + s)), 0.10f, 0.10f, 7)
        // A few rocks at the tips and beach umbrellas on the outer shore.
        color(0x9C9488)
        listOf(-1.98f to 12.9f, -1.95f to 13.8f, 1.93f to 12.6f).forEach { (a, r) -> val p = ring(a, r); blob(p.x, 0.18f, p.z, 0.55f, 0.42f, 0.5f, 0.9f, 10, 7) }
        listOf(-0.42f to Coral, 0.58f to Gold).forEach { (a, c) -> val p = ring(a, 17.4f); at(p.x, p.y, p.z) { umbrella(c) } }
    }.build()

    private fun MeshBuilder.terrain() {
        val cells = 84
        val step = SIZE / cells
        fun pos(i: Int, j: Int): V3 { val x = -SIZE / 2 + i * step; val z = -SIZE / 2 + j * step; return V3(x, height(x, z), z) }
        fun nrm(p: V3): V3 { val d = 0.3f; return V3(height(p.x - d, p.z) - height(p.x + d, p.z), 2f * d, height(p.x, p.z - d) - height(p.x, p.z + d)).unit() }
        fun put(p: V3) {
            val e = edge(p.x, p.z)
            val sand = mix(SandLo, SandHi, clamp01(e * 0.9f))
            val green = mix(Grass, GrassHi, 0.5f + 0.5f * sin(p.x * 1.3f) * sin(p.z * 1.7f + 1f))
            color(mix(sand, green, ease((e - 1.55f) / 0.55f)))
            vertex(p, nrm(p), 0f, 1f - shadow(p.x, p.z))
        }
        for (j in 0 until cells) for (i in 0 until cells) {
            val a = pos(i, j); val b = pos(i + 1, j); val c = pos(i + 1, j + 1); val d = pos(i, j + 1)
            if (maxOf(a.y, b.y, c.y, d.y) < -0.12f) continue
            put(a); put(d); put(c); put(a); put(c); put(b)
        }
    }

    private fun MeshBuilder.tower() = at(lighthouse.x, lighthouse.y, lighthouse.z) { plain { lighthouseTower(Coral, 1f) } }

    private fun MeshBuilder.umbrella(c: Int) {
        color(White); tube(listOf(V3(0f, 0f, 0f), V3(0.18f, 1.5f, 0f)), 0.05f, 0.05f, 6)
        for (i in 0 until 8) { color(if (i % 2 == 0) c else White); val a0 = i * PI.toFloat() / 4f; val a1 = a0 + PI.toFloat() / 4f; tri(V3(0.18f, 1.75f, 0f), V3(0.18f + cos(a1) * 1.05f, 1.32f, sin(a1) * 1.05f), V3(0.18f + cos(a0) * 1.05f, 1.32f, sin(a0) * 1.05f)) }
    }
}

private fun mix(a: Int, b: Int, t: Float): Int {
    fun ch(s: Int) = (((a shr s) and 255) + (((b shr s) and 255) - ((a shr s) and 255)) * t).toInt().coerceIn(0, 255)
    return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

private fun MeshBuilder.lighthouseTower(band: Int, s: Float) {
    color(0xE6DECB); lathe(0f, 0f, listOf(1.75f * s to -0.2f, 1.75f * s to 0.35f, 1.55f * s to 0.42f, 0f to 0.43f))
    val bottom = 1.18f * s; val top = 0.78f * s
    fun rad(y: Float) = bottom + (top - bottom) * (y / 8.6f)
    color(White); lathe(0f, 0f, listOf(rad(0f) * 1.12f to 0.35f, rad(0.8f) to 0.9f, rad(3.2f) to 3.4f))
    color(band); lathe(0f, 0f, listOf(rad(3.2f) to 3.4f, rad(5.2f) to 5.4f))
    color(White); lathe(0f, 0f, listOf(rad(5.2f) to 5.4f, rad(8.4f) to 8.9f, 1.05f * s to 9.25f))
    color(Navy); lathe(0f, 0f, listOf(0f to 9.2f, 1.28f * s to 9.25f, 1.28f * s to 9.45f, 0f to 9.47f))
    for (i in 0 until 10) { val a = i * PI.toFloat() / 5f; tube(listOf(V3(cos(a) * 1.2f * s, 9.4f, sin(a) * 1.2f * s), V3(cos(a) * 1.2f * s, 9.95f, sin(a) * 1.2f * s)), 0.035f, 0.035f, 5) }
    lathe(0f, 0f, listOf(1.17f * s to 9.93f, 1.25f * s to 9.97f, 1.17f * s to 10.02f))
    color(Lamp, 1f); lathe(0f, 0f, listOf(0.62f * s to 9.45f, 0.62f * s to 10.75f))
    color(Navy); for (i in 0 until 6) { val a = i * PI.toFloat() / 3f; tube(listOf(V3(cos(a) * 0.66f * s, 9.45f, sin(a) * 0.66f * s), V3(cos(a) * 0.66f * s, 10.8f, sin(a) * 0.66f * s)), 0.04f, 0.04f, 5) }
    color(band); lathe(0f, 0f, listOf(0f to 10.72f, 0.95f * s to 10.75f, 0.86f * s to 11.05f, 0.55f * s to 11.4f, 0.14f * s to 11.62f, 0.05f * s to 12.1f, 0f to 12.15f))
    color(Navy); for (y in listOf(2.2f, 4.3f, 7.0f)) box(0f, y, rad(y) - 0.02f, 0.34f * s, 0.6f, 0.14f, 0.3f)
    color(TimberDark); box(0f, 0.95f, rad(0.9f) - 0.0f, 0.62f * s, 1.15f, 0.2f, 0.25f)
}

private fun MeshBuilder.house(roof: Int) {
    color(0xE9DFC9); box(0f, 0.08f, 0f, 2.35f, 0.3f, 2.0f)
    color(White); box(0f, 0.72f, 0f, 2.0f, 1.25f, 1.66f, 0.10f)
    // Gable roof with overhang
    val y0 = 1.22f; val y1 = 2.15f; val hx = 1.28f; val hz = 1.18f; val t = 0.16f
    color(roof)
    for (s in listOf(-1f, 1f)) {
        val a = V3(-hx, y0, s * hz); val b = V3(hx, y0, s * hz); val c = V3(hx, y1, 0f); val d = V3(-hx, y1, 0f)
        if (s > 0) quad(a, b, c, d) else quad(b, a, d, c)
        val a2 = V3(-hx, y0 - t, s * hz); val b2 = V3(hx, y0 - t, s * hz)
        color(mix(roof, 0x000000, 0.22f)); if (s > 0) quad(a2, b2, b, a) else quad(b2, a2, a, b); color(roof)
    }
    for (s in listOf(-1f, 1f)) {
        val x = s * hx
        color(mix(roof, 0x000000, 0.16f))
        for (q in listOf(-1f, 1f)) { val a = V3(x, y0 - t, q * hz); val b = V3(x, y0, q * hz); val c = V3(x, y1, 0f); val d = V3(x, y1 - t * 1.2f, 0f); if (s * q > 0) quad(b, a, d, c) else quad(a, b, c, d) }
        color(White); val gx = s * 0.99f; if (s > 0) tri(V3(gx, y0 - 0.1f, 0.83f), V3(gx, y0 - 0.1f, -0.83f), V3(gx, y1 - 0.22f, 0f)) else tri(V3(gx, y0 - 0.1f, -0.83f), V3(gx, y0 - 0.1f, 0.83f), V3(gx, y1 - 0.22f, 0f))
    }
    color(TimberDark); box(-0.45f, 0.62f, 0.83f, 0.46f, 0.86f, 0.10f); box(0.45f, 0.62f, -0.83f, 0.46f, 0.86f, 0.10f)
    color(Lamp, 0.9f); box(0.48f, 0.78f, 0.83f, 0.48f, 0.46f, 0.10f); box(-0.48f, 0.78f, -0.83f, 0.48f, 0.46f, 0.10f); box(1.0f, 0.78f, 0f, 0.10f, 0.46f, 0.52f); box(-1.0f, 0.78f, 0f, 0.10f, 0.46f, 0.52f)
}

private fun MeshBuilder.palm(h: Float, seed: Int) {
    val lean = 0.9f + 0.35f * (seed % 3)
    val pts = List(9) { i -> val t = i / 8f; V3(lean * t * t, h * t, 0.18f * sin(t * 3f)) }
    color(Bark); tube(pts, 0.24f, 0.13f, 8, sway = 0.55f, stripe = 0.13f)
    val top = pts.last()
    for (i in 0 until 9) {
        val a = i * 2f * PI.toFloat() / 9f + seed * 0.7f
        color(if (i % 2 == 0) Leaf else 0x3DB366)
        frond(top, a, 2.35f + 0.25f * (i % 3), 0.95f + 0.25f * (i % 2), 1.75f, 0.38f, 1f)
    }
    color(0x7A4E2B); for (i in 0..2) { val a = i * 2.1f; blob(top.x + cos(a) * 0.22f, top.y - 0.14f, top.z + sin(a) * 0.22f, 0.17f, 0.19f, 0.17f, 1f, 8, 6) }
}

/** The boat that sails around the island. */
fun boatMesh(band: Int = Coral): Mesh = MeshBuilder().apply { dhoni(band) }.build()

private fun MeshBuilder.dhoni(band: Int) {
    val n = 14
    fun half(t: Float) = 0.62f * (1f - (2f * t - 1f).let { it * it * it * it })
    fun sheer(t: Float) = 0.52f + 0.95f * (2f * t - 1f).let { it * it * it * it }
    fun keel(t: Float) = -0.25f + 0.55f * (2f * t - 1f).let { it * it * it * it }
    for (i in 0 until n) {
        val t0 = i / n.toFloat(); val t1 = (i + 1) / n.toFloat(); val x0 = -2.4f + 4.8f * t0; val x1 = -2.4f + 4.8f * t1
        for (s in listOf(-1f, 1f)) {
            fun p(x: Float, t: Float, k: Float) = V3(x, keel(t) + (sheer(t) - keel(t)) * k, s * half(t) * sqrt(k))
            for (q in 0 until 5) {
                val k0 = q / 5f; val k1 = (q + 1) / 5f
                color(if (q == 4) band else if (q == 3) White else TimberDark)
                val a = p(x0, t0, k0); val b = p(x1, t1, k0); val c = p(x1, t1, k1); val d = p(x0, t0, k1)
                if (s > 0) quad(a, b, c, d) else quad(b, a, d, c)
            }
        }
        color(Timber); quad(V3(x0, 0.30f, half(t0) * 0.8f), V3(x1, 0.30f, half(t1) * 0.8f), V3(x1, 0.30f, -half(t1) * 0.8f), V3(x0, 0.30f, -half(t0) * 0.8f))
    }
    color(TimberDark); tube(listOf(V3(0f, 0.2f, 0f), V3(0f, 4.6f, 0f)), 0.08f, 0.05f, 7)
    // Sails belly out in the breeze.
    fun sail(x0: Float, x1: Float, y0: Float, y1: Float, belly: Float) {
        val m = 7
        for (j in 0 until m) for (i in 0 until m) {
            fun p(i: Int, j: Int): V3 { val v = j / m.toFloat(); val u = i / m.toFloat() * (1f - v); return V3(x0 + (x1 - x0) * u, y0 + (y1 - y0) * v, belly * sin(u * PI.toFloat() * 0.9f + 0.15f) * (1f - v * 0.6f)) }
            color(if (j in 2..2) band else White)
            quad(p(i, j), p(i + 1, j), p(i + 1, j + 1), p(i, j + 1))
        }
    }
    sail(0.12f, 2.3f, 0.95f, 4.5f, 0.42f); sail(-0.12f, -1.9f, 0.95f, 3.9f, 0.34f)
}

/** One soft cloud. */
fun cloudMesh(): Mesh = MeshBuilder().apply {
    color(0xFFFFFF)
    listOf(floatArrayOf(0f, 0f, 0f, 1.5f, 0.85f, 1.1f), floatArrayOf(1.5f, -0.15f, 0.1f, 1.1f, 0.6f, 0.85f), floatArrayOf(-1.5f, -0.2f, 0f, 1.15f, 0.55f, 0.85f), floatArrayOf(0.55f, 0.5f, -0.1f, 0.95f, 0.65f, 0.8f), floatArrayOf(-2.5f, -0.35f, 0f, 0.6f, 0.3f, 0.5f))
        .forEach { blob(it[0], it[1], it[2], it[3], it[4], it[5], 1f, 16, 10) }
}.build()

/** Small 3D things for empty screens, headers and tiles. Each fits a ball of radius 5 about the origin. */
enum class Thing { Boat, Fish, Shop, Chat, Lighthouse, Islet, Drop, Ballot, Chest, Letter, Heart, Shell }

fun thingMesh(kind: Thing, tint: Int): Mesh = MeshBuilder().apply {
    val dark = mix(tint, 0x000000, 0.22f); val light = mix(tint, 0xFFFFFF, 0.35f)
    when (kind) {
        Thing.Boat -> at(0f, -2.9f, 0f, scale = 1.55f) { dhoni(tint) }
        Thing.Fish -> {
            // A yellowfin, Minicoy's catch: dark blue back, silver belly, gold fins.
            val n = 30; val seg = 22
            fun ring(t: Float): Pair<Float, Float> { val e = sin((t.toDouble()).coerceIn(0.0, 1.0) * PI).toFloat(); val f = e * (1f - 0.28f * t); return 1.75f * f to 1.05f * f }
            fun p(i: Int, j: Int): V3 { val t = i / n.toFloat(); val (ry, rz) = ring(t); val a = 2f * PI.toFloat() * j / seg; return V3(3.9f - 7.2f * t, ry * sin(a), rz * cos(a)) }
            for (i in 0 until n) for (j in 0 until seg) {
                fun nr(v: V3, i: Int): V3 { val (ry, rz) = ring(i / n.toFloat()); return if (ry < 0.01f) V3(if (i == 0) 1f else -1f, 0f, 0f) else V3(0.12f * (v.x), v.y / (ry * ry) * 1.2f, v.z / (rz * rz) * 1.2f).unit() }
                val a = p(i, j); val b = p(i + 1, j); val c = p(i + 1, j + 1); val d = p(i, j + 1)
                fun put(v: V3, i: Int) { val y = v.y; color(if (y > 0.42f) 0x1F5F96 else if (y > 0.05f) mix(0xCFE3EC, 0x1F5F96, (y - 0.05f) / 0.37f) else 0xEEF4F5); vertex(v, nr(v, i)) }
                put(a, i); put(d, i); put(c, i + 1); put(a, i); put(c, i + 1); put(b, i + 1)
            }
            color(Gold)
            fun fin(a: V3, b: V3, c: V3) { val z = 0.09f; tri(a + V3(0f, 0f, z), b + V3(0f, 0f, z), c); tri(b - V3(0f, 0f, z), a - V3(0f, 0f, z), c) }
            fin(V3(0.6f, 1.35f, 0f), V3(-0.9f, 1.2f, 0f), V3(-1.5f, 3.2f, 0f)); fin(V3(-0.2f, -1.3f, 0f), V3(-1.4f, -1.0f, 0f), V3(-1.9f, -2.8f, 0f))
            color(tint); fin(V3(-3.0f, 0.25f, 0f), V3(-3.2f, -0.05f, 0f), V3(-4.8f, 2.4f, 0f)); fin(V3(-3.0f, -0.25f, 0f), V3(-3.2f, 0.05f, 0f), V3(-4.8f, -2.4f, 0f))
            for (s in listOf(-1f, 1f)) { color(White); blob(2.75f, 0.28f, s * 0.60f, 0.27f, 0.27f, 0.12f, 1f, 12, 8); color(Navy); blob(2.80f, 0.28f, s * 0.68f, 0.16f, 0.16f, 0.09f, 1f, 10, 7) }
            color(Gold); for (s in listOf(-1f, 1f)) tri(V3(1.4f, -0.2f, s * 0.92f), V3(0.9f, -0.5f, s * 0.95f), V3(-0.3f, -0.9f, s * 1.75f))
        }
        Thing.Shop -> at(0f, -3.3f, 0f) {
            color(0xF3DFB4); box(0f, 0f, 0.2f, 7.6f, 0.4f, 6.2f); color(White); box(0f, 2.3f, -0.3f, 6.2f, 4.3f, 4.2f, 0.08f)
            color(dark); box(0f, 4.65f, -0.3f, 6.7f, 0.5f, 4.7f)
            for (i in 0 until 7) { color(if (i % 2 == 0) tint else White); val x0 = -3.15f + i * 0.9f; val x1 = x0 + 0.9f
                quad(V3(x0, 3.35f, 3.2f), V3(x1, 3.35f, 3.2f), V3(x1, 4.3f, 1.8f), V3(x0, 4.3f, 1.8f)); quad(V3(x0, 2.95f, 3.2f), V3(x1, 2.95f, 3.2f), V3(x1, 3.35f, 3.2f), V3(x0, 3.35f, 3.2f)); quad(V3(x1, 3.3f, 3.15f), V3(x0, 3.3f, 3.15f), V3(x0, 4.2f, 1.8f), V3(x1, 4.2f, 1.8f)) }
            color(TimberDark); box(-1.7f, 1.6f, 1.85f, 1.3f, 2.6f, 0.2f); color(Gold); blob(-1.25f, 1.55f, 2.0f, 0.12f, 0.12f, 0.12f)
            color(Lamp, 0.9f); box(1.2f, 1.9f, 1.85f, 2.5f, 1.4f, 0.2f)
            color(Navy); box(0f, 5.65f, 0.4f, 4.2f, 1.3f, 0.5f, 0.2f); color(Gold); for (i in -1..1) blob(i * 1.1f, 5.65f, 0.72f, 0.26f, 0.26f, 0.12f)
            color(Timber); box(1.5f, 0.6f, 2.85f, 1.7f, 0.75f, 0.9f); val fruit = intArrayOf(Coral, Gold, 0x8CCB5E, Coral, Gold); for (i in 0..4) { color(fruit[i]); blob(0.9f + i * 0.3f, 1.05f, 2.8f + (i % 2) * 0.2f, 0.24f, 0.24f, 0.24f, 1f, 10, 7) }
        }
        Thing.Chat -> {
            color(tint); box(0.5f, 0.7f, 0f, 7.4f, 5.2f, 2.2f, 0.42f)
            extrude(listOf(-2.6f to -1.6f, -0.4f to -1.6f, -2.9f to -3.7f), -0.55f, 0.55f, 0.18f, -2f, -2.3f)
            color(White); for (i in -1..1) blob(0.5f + i * 1.75f, 0.8f, 1.12f, 0.52f, 0.52f, 0.3f, 1f, 16, 10)
            color(light); box(-2.4f, -2.2f, -1.7f, 3.4f, 2.4f, 1.2f, 0.42f)
        }
        Thing.Lighthouse -> at(0f, -4.7f, 0f, scale = 0.76f) {
            color(SandHi); lathe(0f, 0f, listOf(4.4f to -0.4f, 4.1f to 0.1f, 3.2f to 0.45f, 0f to 0.5f)); color(Grass); lathe(0f, 0f, listOf(3.0f to 0.4f, 2.6f to 0.75f, 0f to 0.85f))
            at(0f, 0.6f, 0f) { lighthouseTower(tint, 1.15f) }; at(2.0f, 0.55f, 0.7f, scale = 0.62f) { palm(4f, 1) }
        }
        Thing.Islet -> at(0f, -3.6f, 0f) {
            color(SandLo); lathe(0f, 0f, listOf(4.7f to -0.5f, 4.4f to 0.0f, 3.3f to 0.5f)); color(SandHi); lathe(0f, 0f, listOf(3.3f to 0.5f, 1.8f to 0.95f, 0f to 1.1f)); color(Grass); lathe(-0.6f, -0.4f, listOf(2.1f to 0.75f, 1.6f to 1.15f, 0f to 1.35f), 24)
            at(-0.8f, 0.9f, -0.4f, scale = 1.32f) { palm(4.3f, 2) }; at(1.7f, 0.7f, 1.2f, 0.6f, 0.9f) { color(Timber); box(0f, 0.6f, 0f, 1.5f, 0.14f, 0.7f); color(tint); box(-0.75f, 1.0f, 0f, 0.14f, 1.0f, 0.7f) }
            color(Coral); blob(0.4f, 1.0f, 2.5f, 0.42f, 0.42f, 0.42f)
        }
        Thing.Drop -> {
            val red = 0xE23F4B
            color(red); lathe(0f, 0f, List(21) { i -> val t = i / 20f; val y = -4f + 8.6f * t; val r = if (t < 0.38f) 3.1f * sqrt(max(0f, 1f - ((t - 0.38f) / 0.38f).let { it * it })) else 3.1f * (1f - ease((t - 0.38f) / 0.62f)).let { it * (0.72f + 0.28f * it) }; r to y }, 40, smooth = true)
            color(White); box(0f, -0.75f, 2.85f, 0.75f, 2.5f, 0.9f, 0.25f); box(0f, -0.75f, 2.85f, 2.5f, 0.75f, 0.9f, 0.25f)
        }
        Thing.Ballot -> at(0f, -3.9f, 0f) {
            color(tint); box(0f, 2.2f, 0f, 6.2f, 4.4f, 4.4f, 0.10f); color(dark); box(0f, 4.6f, 0f, 6.9f, 0.7f, 5.1f, 0.14f); color(Navy); box(0f, 4.93f, 0f, 3.6f, 0.12f, 0.6f, 0.2f)
            color(White); at(0f, 6.2f, 0f) { box(0f, 0f, 0f, 3.0f, 3.0f, 0.22f, 0.10f); color(Leaf); tube(listOf(V3(-0.8f, 0.1f, 0.18f), V3(-0.2f, -0.5f, 0.18f), V3(0.9f, 0.8f, 0.18f)), 0.16f, 0.16f, 8) }
            color(White); box(0f, 2.2f, 2.2f, 3.2f, 2.2f, 0.2f, 0.14f); color(Leaf); tube(listOf(V3(-0.8f, 2.2f, 2.38f), V3(-0.2f, 1.6f, 2.38f), V3(0.95f, 2.9f, 2.38f)), 0.17f, 0.17f, 8)
        }
        Thing.Chest -> at(0f, -2.7f, 0f) {
            color(Timber); box(0f, 1.4f, 0f, 7f, 2.8f, 4.4f, 0.10f)
            color(TimberDark)
            val m = 14
            fun lid(x: Float, a: Float) = V3(x, 2.85f + 1.9f * sin(a), 2.25f * cos(a))
            for (i in 0 until m) {
                val a0 = PI.toFloat() * i / m
                val a1 = PI.toFloat() * (i + 1) / m
                quad(lid(-3.5f, a0), lid(-3.5f, a1), lid(3.5f, a1), lid(3.5f, a0))
                tri(V3(3.5f, 2.85f, 0f), lid(3.5f, a0), lid(3.5f, a1))
                tri(V3(-3.5f, 2.85f, 0f), lid(-3.5f, a1), lid(-3.5f, a0))
            }
            color(Gold); for (x in listOf(-3.3f, -1.5f, 1.5f, 3.3f)) { box(x, 1.4f, 0f, 0.42f, 2.95f, 4.6f, 0.12f); tube(List(15) { i -> val a = PI.toFloat() * i / 14f; V3(x, 2.85f + 1.95f * sin(a), 2.28f * cos(a)) }, 0.2f, 0.2f, 6) }
            box(0f, 2.8f, 0f, 7.15f, 0.36f, 4.62f, 0.14f); box(0f, 2.5f, 2.35f, 1.1f, 1.3f, 0.4f, 0.3f); color(Navy); blob(0f, 2.5f, 2.58f, 0.2f, 0.28f, 0.08f)
        }
        Thing.Letter -> {
            color(White); box(0f, 0f, 0f, 8.2f, 5.6f, 1.0f, 0.08f)
            color(tint); val z = 0.52f; val t = 0.28f
            fun flap(a: V3, b: V3, c: V3) { tri(a + V3(0f, 0f, z), b + V3(0f, 0f, z), c + V3(0f, 0f, z + t)) }
            flap(V3(-4.0f, 2.72f, 0f), V3(0f, -0.35f, 0f), V3(4.0f, 2.72f, 0f)); color(light); flap(V3(-4.0f, 2.3f, 0f), V3(-4.0f, -2.6f, 0f), V3(-0.5f, -0.35f, -0.1f)); flap(V3(4.0f, 2.3f, 0f), V3(0.5f, -0.35f, -0.1f), V3(4.0f, -2.6f, 0f))
            color(Coral); blob(0f, -0.1f, 0.95f, 0.85f, 0.85f, 0.26f, 0.9f)
        }
        Thing.Heart -> { color(tint); extrude(List(56) { i -> val a = 2f * PI.toFloat() * i / 56f; (3.9f * sin(a).let { it * it * it }) to (0.25f * (13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a)) + 0.35f) }, -1.25f, 1.25f, 1.0f, 0f, 0.2f); color(White); blob(-1.7f, 1.7f, 1.18f, 0.55f, 0.36f, 0.12f) }
        Thing.Shell -> {
            // A scallop: ribs fanning from the hinge.
            val ribs = 9
            for (i in 0 until ribs) { val a = (-0.92f + 1.84f * i / (ribs - 1)); color(if (i % 2 == 0) tint else light); val len = 6.6f - 1.1f * abs(a); tube(List(9) { k -> val s = k / 8f; V3(sin(a) * len * s, -3.2f + cos(a) * len * s, 1.5f * sin(s * 2.4f)) }, 0.32f, 0.92f, 10) }
            color(dark); box(0f, -3.35f, 0.2f, 2.2f, 0.9f, 0.9f, 0.4f)
        }
    }
}.build()
