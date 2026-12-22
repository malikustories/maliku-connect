package com.minicoy.connect.ui.sea

/**
 * A tiny software canvas for the pixel-art sea, the one thing in the app drawn in pixels. The screen
 * shows it enlarged with hard edges. Plain Kotlin with no Android types, so it runs off the main
 * thread and can be rendered to an image on a computer.
 */
class PixelBuffer(val w: Int, val h: Int) {
    /** ARGB, row by row from the top. */
    val px = IntArray(w * h)

    fun clear(color: Int = 0) = px.fill(color)

    fun set(x: Int, y: Int, color: Int) {
        if (x in 0 until w && y in 0 until h) px[y * w + x] = color
    }

    fun get(x: Int, y: Int): Int = if (x in 0 until w && y in 0 until h) px[y * w + x] else 0

    /** Mixes [color] over what is there; [a] is 0..1. */
    fun blend(x: Int, y: Int, color: Int, a: Float) {
        if (x in 0 until w && y in 0 until h) {
            val i = y * w + x
            px[i] = if (px[i] ushr 24 == 0) withAlpha(color, a) else mixArgb(px[i], color, a)
        }
    }
}

fun rgb(hex: Int): Int = 0xFF000000.toInt() or hex

fun withAlpha(c: Int, a: Float): Int = (c and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24)

fun mixArgb(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun ch(s: Int): Int {
        val x = (a ushr s) and 255
        val y = (b ushr s) and 255
        return (x + (y - x) * k + 0.5f).toInt()
    }
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

/** Ordered 4×4 dither threshold, 0..1: the classic pixel-art way to blend two colours. */
fun bayer(x: Int, y: Int): Float = (BAYER[((y and 3) shl 2) or (x and 3)] + 0.5f) / 16f

/** Repeatable noise, 0..1. */
fun hash01(x: Int, y: Int, seed: Int = 0): Float {
    var n = x * 374761393 + y * 668265263 + seed * 1274126177
    n = (n xor (n ushr 13)) * 1274126177
    return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
}

internal fun smooth(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
internal fun fract(v: Float): Float = v - kotlin.math.floor(v)
