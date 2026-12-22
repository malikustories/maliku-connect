package com.minicoy.connect.ui.three

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** Draws a 3D frame on the processor with the same light as the app's shader. Only for screen pictures. */
internal object SoftPainter {
    private val meshes = HashMap<String, Mesh>()
    private fun mesh(key: String) = meshes.getOrPut(key) {
        when {
            key == "island" -> MinicoyIsland.build(GlStage.roofs)
            key == "cloud" -> cloudMesh()
            key.startsWith("boat:") -> boatMesh(key.substringAfter(':').toInt(16))
            else -> key.split(':').let { (kind, tint) -> thingMesh(Thing.valueOf(kind), tint.toInt(16)) }
        }
    }

    fun paint(f: Frame3D, w0: Int, h0: Int): Bitmap {
        val s = 2; val w = w0 * s; val h = h0 * s
        val depth = FloatArray(w * h) { 1e9f }; val col = FloatArray(w * h * 3); val hit = BooleanArray(w * h)
        val half = tan(Math.toRadians(f.lens / 2.0)).toFloat()
        val focal = min(w, h) / 2f / half
        val cy = cos(f.yaw); val sy = sin(f.yaw); val cp = cos(f.pitch); val sp = sin(f.pitch)
        val lx = if (f.island) 0.52f else -0.42f; val lz = if (f.island) 0.39f else 0.50f
        val a0 = if (f.island) f.yaw else 0f
        val sun = V3(lx * cos(a0) + lz * sin(a0), 0.76f, -lx * sin(a0) + lz * cos(a0)).unit()
        val night = 1f - f.day
        for (n in f.nodes) {
            val d = mesh(n.key).data
            val ct = cos(n.turn); val st = sin(n.turn)
            val x = FloatArray(3); val y = FloatArray(3); val z = FloatArray(3)
            val sx = FloatArray(3); val sv = FloatArray(3); val sz = FloatArray(3); val nn = Array(3) { V3(0f, 0f, 0f) }
            var i = 0
            while (i < d.size) {
                for (k in 0..2) {
                    val o = i + k * Mesh.STRIDE
                    val mx = (d[o] * ct + d[o + 2] * st) * n.scale + n.x; val my = d[o + 1] * n.scale + n.y; val mz = (-d[o] * st + d[o + 2] * ct) * n.scale + n.z
                    x[k] = mx * cy + mz * sy; y[k] = my; z[k] = -mx * sy + mz * cy
                    val nx = d[o + 3] * ct + d[o + 5] * st; val nz = -d[o + 3] * st + d[o + 5] * ct
                    nn[k] = V3(nx * cy + nz * sy, d[o + 4], -nx * sy + nz * cy)
                    val up = my - f.lookY
                    val vz = f.distance - (up * sp + z[k] * cp)
                    sx[k] = w / 2f + x[k] * focal / vz; sv[k] = h / 2f - (up * cp - z[k] * sp) * focal / vz; sz[k] = vz
                }
                val area = (sx[1] - sx[0]) * (sv[2] - sv[0]) - (sx[2] - sx[0]) * (sv[1] - sv[0])
                if (abs(area) > 1e-6f) for (py in max(0, floor(min(sv[0], min(sv[1], sv[2]))).toInt())..min(h - 1, ceil(max(sv[0], max(sv[1], sv[2]))).toInt()))
                    for (px in max(0, floor(min(sx[0], min(sx[1], sx[2]))).toInt())..min(w - 1, ceil(max(sx[0], max(sx[1], sx[2]))).toInt())) {
                        val qx = px + 0.5f; val qy = py + 0.5f
                        val b1 = ((qx - sx[0]) * (sv[2] - sv[0]) - (sx[2] - sx[0]) * (qy - sv[0])) / area
                        val b2 = ((sx[1] - sx[0]) * (qy - sv[0]) - (qx - sx[0]) * (sv[1] - sv[0])) / area
                        val b0 = 1f - b1 - b2
                        if (b0 < 0f || b1 < 0f || b2 < 0f) continue
                        val at = b0 * sz[0] + b1 * sz[1] + b2 * sz[2]
                        val q = py * w + px
                        val height = b0 * y[0] + b1 * y[1] + b2 * y[2]
                        if (at >= depth[q] || (f.island && height < 0f)) continue
                        var nr = (nn[0] * b0 + nn[1] * b1 + nn[2] * b2).unit()
                        val v = V3(-(b0 * x[0] + b1 * x[1] + b2 * x[2]), f.lookY + f.distance * sp - height, f.distance * cp - (b0 * z[0] + b1 * z[1] + b2 * z[2])).unit()
                        if (nr.dot(v) < 0f) nr = nr * -1f
                        depth[q] = at; hit[q] = true
                        val hemi = nr.y * 0.5f + 0.5f; val lit = max(0f, (nr.dot(sun) + 0.18f) / 1.18f); val rim = (1f - max(0f, nr.dot(v))).pow(3)
                        val shine = max(0f, nr.dot((sun + v).unit())).pow(36) * 0.16f * (f.day + 0.3f * night)
                        fun g(c: Int) = b0 * d[i + c] + b1 * d[i + Mesh.STRIDE + c] + b2 * d[i + 2 * Mesh.STRIDE + c]
                        val glow = g(9)
                        for (c in 0..2) {
                            val base = g(6 + c)
                            val amb = (LOW[c] + (HIGH[c] - LOW[c]) * hemi) * f.day + (LOW_N[c] + (HIGH_N[c] - LOW_N[c]) * hemi) * night
                            var out = base * (amb + (SUN[c] * f.day + MOON[c] * night) * lit) + rim * 0.09f + shine
                            out += (base * 1.12f - out) * glow * (0.45f + 0.55f * night)
                            col[q * 3 + c] = out.coerceIn(0f, 1f)
                        }
                    }
                i += 3 * Mesh.STRIDE
            }
        }
        val px = IntArray(w0 * h0)
        for (yy in 0 until h0) for (xx in 0 until w0) {
            var r = 0f; var g = 0f; var b = 0f; var a = 0
            for (j in 0 until s) for (i in 0 until s) { val q = (yy * s + j) * w + xx * s + i; if (hit[q]) { a++; r += col[q * 3]; g += col[q * 3 + 1]; b += col[q * 3 + 2] } }
            if (a > 0) px[yy * w0 + xx] = ((a * 255 / (s * s)) shl 24) or ((r / a * 255).toInt() shl 16) or ((g / a * 255).toInt() shl 8) or (b / a * 255).toInt()
        }
        return Bitmap.createBitmap(px, w0, h0, Bitmap.Config.ARGB_8888)
    }

    private val LOW = floatArrayOf(0.50f, 0.47f, 0.44f); private val HIGH = floatArrayOf(0.72f, 0.80f, 0.90f)
    private val LOW_N = floatArrayOf(0.07f, 0.11f, 0.21f); private val HIGH_N = floatArrayOf(0.22f, 0.32f, 0.54f)
    private val SUN = floatArrayOf(0.52f, 0.46f, 0.34f); private val MOON = floatArrayOf(0.13f, 0.19f, 0.30f)
}
