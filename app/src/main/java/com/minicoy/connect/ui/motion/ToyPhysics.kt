package com.minicoy.connect.ui.motion

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class ToyKind { Ball, Coconut, Buoy, Star, Shell, Turtle }

class Toy(val kind: ToyKind, var x: Float, var y: Float, val r: Float) {
    var vx = 0f; var vy = 0f
    var angle = 0f; var spin = 0f
    val mass: Float get() = r * r * when (kind) { ToyKind.Ball, ToyKind.Buoy -> 0.5f; ToyKind.Coconut -> 1.4f; else -> 1f }
    val bounce: Float get() = when (kind) { ToyKind.Ball -> 0.74f; ToyKind.Buoy -> 0.55f; ToyKind.Coconut -> 0.34f; else -> 0.28f }
    internal var held = false
    internal var goalX = 0f; internal var goalY = 0f
}

/**
 * Beach toys as round bodies: gravity, bouncing, rolling with grip, knocking into each other, and a
 * springy pull while a finger holds one. Units are dp; y grows downwards.
 */
class ToyWorld(var w: Float, var h: Float) {
    val toys = ArrayList<Toy>()
    /** Pull of gravity; the login beach tips this with the phone. */
    var gx = 0f
    var gy = 520f
    /** The ground under a column. */
    var floor: (Float) -> Float = { h }
    /** Called with the column and speed when something lands hard. */
    var onThud: (Float, Float) -> Unit = { _, _ -> }
    private var quiet = 0f

    /** A toy is held or on the move, so it needs the screen's full rate to look smooth. */
    val lively: Boolean get() = toys.any { it.held || it.vx * it.vx + it.vy * it.vy > 3600f }
    /** Everything has come to rest. */
    val calm: Boolean get() = quiet > 0.4f

    fun grab(x: Float, y: Float): Toy? {
        val t = toys.minByOrNull { val dx = it.x - x; val dy = it.y - y; dx * dx + dy * dy } ?: return null
        val dx = t.x - x; val dy = t.y - y
        if (dx * dx + dy * dy > (t.r + 16f) * (t.r + 16f)) return null
        t.held = true; t.goalX = x; t.goalY = y
        quiet = 0f
        return t
    }

    fun drag(t: Toy, x: Float, y: Float) { t.goalX = x; t.goalY = y }

    fun release(t: Toy) {
        t.held = false
        val v = sqrt(t.vx * t.vx + t.vy * t.vy)
        if (v > 1300f) { t.vx *= 1300f / v; t.vy *= 1300f / v }
    }

    /** Makes everything near a point hop, as if the sand was thumped. */
    fun kick(x: Float, y: Float, power: Float) { quiet = 0f; toys.forEach {
        val dx = it.x - x; val dy = it.y - y
        val d = max(12f, sqrt(dx * dx + dy * dy))
        val k = power * 6f / (1f + d * 0.012f)
        it.vx += dx / d * k * 0.7f; it.vy -= k; it.spin += dx / d * k * 0.02f
    } }

    fun step(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0f, 0.05f) / 4f
        repeat(4) { solve(dt) }
        quiet = if (toys.any { it.held || it.vx * it.vx + it.vy * it.vy > 144f }) 0f else quiet + dt * 4f
    }

    private fun solve(dt: Float) {
        toys.forEach { t ->
            if (t.held) {
                // A stiff, well-damped spring to the finger: it lags a little and swings.
                t.vx += ((t.goalX - t.x) * 420f - t.vx * 30f) * dt
                t.vy += ((t.goalY - t.y) * 420f - t.vy * 30f) * dt
                t.spin += (-t.angle.let { a -> atan2(sin(a), cos(a)) } * 10f - t.spin * 5f + t.vx * 0.05f) * dt
            } else { t.vx += gx * dt; t.vy += gy * dt }
            t.vx *= 1f - 0.12f * dt; t.vy *= 1f - 0.12f * dt; t.spin *= 1f - 0.5f * dt
            t.x += t.vx * dt; t.y += t.vy * dt; t.angle += t.spin * dt
            if (t.x < t.r) { t.x = t.r; if (t.vx < 0) t.vx = -t.vx * t.bounce }
            if (t.x > w - t.r) { t.x = w - t.r; if (t.vx > 0) t.vx = -t.vx * t.bounce }
            if (t.y < t.r && t.held.not() && t.vy < 0 && t.y < -h) { t.vy = 0f }
            val ground = floor(t.x) - t.r
            if (t.y > ground) {
                t.y = ground
                if (t.vy > 0f) {
                    if (t.vy > 120f) onThud(t.x, t.vy)
                    t.vy = if (t.vy < 46f) 0f else -t.vy * t.bounce
                }
                // Grip: sliding turns into rolling.
                val slip = t.vx - t.spin * t.r
                val grip = (slip * 7f * dt).coerceIn(-abs(slip), abs(slip))
                t.vx -= grip * 0.6f; t.spin += grip / t.r * 0.8f
                t.vx *= 1f - 0.7f * dt
            }
        }
        for (i in toys.indices) for (j in i + 1 until toys.size) {
            val a = toys[i]; val b = toys[j]
            val dx = b.x - a.x; val dy = b.y - a.y
            val reach = a.r + b.r
            val d2 = dx * dx + dy * dy
            if (d2 >= reach * reach || d2 < 1e-4f) continue
            val d = sqrt(d2); val nx = dx / d; val ny = dy / d
            val ma = if (a.held) 1e5f else a.mass; val mb = if (b.held) 1e5f else b.mass
            val push = (reach - d) / (ma + mb) * 0.85f
            a.x -= nx * push * mb; a.y -= ny * push * mb; b.x += nx * push * ma; b.y += ny * push * ma
            val rel = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny
            if (rel < 0f) {
                val imp = -(1f + min(a.bounce, b.bounce)) * rel / (1f / ma + 1f / mb)
                a.vx -= imp / ma * nx; a.vy -= imp / ma * ny; b.vx += imp / mb * nx; b.vy += imp / mb * ny
                val slide = (b.vx - a.vx) * -ny + (b.vy - a.vy) * nx
                a.spin += slide / a.r * 0.10f; b.spin += slide / b.r * 0.10f
            }
        }
    }
}
