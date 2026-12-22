package com.minicoy.connect.ui.three

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.Matrix
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.asCoroutineDispatcher

/** One thing to draw in a scene: a mesh, where it stands, and which way it is turned. */
internal class Node(val key: String, val x: Float = 0f, val y: Float = 0f, val z: Float = 0f, val turn: Float = 0f, val scale: Float = 1f, val tilt: Float = 0f)

/** Everything one frame needs. [yaw] turns the whole scene; [day] runs from 0 (night) to 1. */
internal class Frame3D(
    val nodes: List<Node>, val yaw: Float, val pitch: Float, val distance: Float, val lookY: Float, val lens: Float,
    val day: Float, val time: Float, val island: Boolean, val beam: Boolean, val sway: Float = 1f,
)

/**
 * The app's one 3D engine: a single drawing thread and graphics context shared by every 3D view, so
 * several small scenes cost little. Uses OpenGL ES 2, which every supported phone has; if a phone
 * refuses, [open] returns null and the caller shows its flat picture instead.
 */
internal object GlStage {
    val dispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, "minicoy-3d").apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } }.asCoroutineDispatcher()

    private var display: EGLDisplay? = null
    private var context: EGLContext? = null
    private var config: EGLConfig? = null
    private var idle: EGLSurface? = null
    private var failed = false
    private var solid = 0
    private var water = 0
    private var beam = 0
    private var shoreMap = 0
    private var quad = 0
    private var cone = 0
    private const val CONE = 16
    private class Loaded(val buffer: Int, val count: Int)
    private val meshes = HashMap<String, Loaded>()

    /** Paints a frame without a graphics chip. Only the screen pictures in src/shots set this. */
    var standIn: ((Frame3D, Int, Int) -> Bitmap)? = null

    /** Village roof colours for the island model, set once at start. */
    @Volatile var roofs: IntArray = intArrayOf(0xEE6A4D)

    private fun start(): Boolean {
        if (failed) return false
        if (context != null) return true
        return runCatching {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val v = IntArray(2)
            check(EGL14.eglInitialize(display, v, 0, v, 1))
            config = choose(4) ?: choose(0) ?: error("no config")
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            check(context != null && context != EGL14.EGL_NO_CONTEXT)
            idle = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, idle, idle, context))
            solid = program(SOLID_VERTEX, SOLID_FRAGMENT)
            water = program(WATER_VERTEX, WATER_FRAGMENT)
            beam = program(BEAM_VERTEX, BEAM_FRAGMENT)
            quad = upload(floatArrayOf(-24f, -24f, 24f, -24f, 24f, 24f, -24f, -24f, 24f, 24f, -24f, 24f))
            shoreMap = shoreTexture()
            cone = upload(coneShape())
        }.onFailure { failed = true; context = null }.isSuccess
    }

    private fun choose(samples: Int): EGLConfig? {
        val out = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        val want = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE,
        )
        return if (EGL14.eglChooseConfig(display, want, 0, out, 0, 1, n, 0) && n[0] > 0) out[0] else null
    }

    /** True once the island can be drawn at once (or never will be, on a phone without 3D). */
    @Volatile var warm = false
        private set

    /** Builds the island ahead of its first appearance. Call on [dispatcher]. */
    fun warmUp() {
        runCatching {
            if (start() && EGL14.eglMakeCurrent(display, idle, idle, context)) listOf("island", "boat:ee6a4d").forEach { key -> meshes.getOrPut(key) { load(key) } }
        }
        warm = true
    }

    /** Call on [dispatcher]. */
    fun open(surface: Surface): Window? {
        if (!start()) return null
        val s = runCatching { EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0) }.getOrNull()
        return if (s == null || s == EGL14.EGL_NO_SURFACE) null else Window(s)
    }

    /** One 3D view on screen. All calls on [dispatcher]. */
    class Window(private val surface: EGLSurface) {
        fun draw(f: Frame3D, w: Int, h: Int): Boolean {
            if (w <= 0 || h <= 0 || !EGL14.eglMakeCurrent(display, surface, surface, context)) return false
            render(f, w, h)
            return EGL14.eglSwapBuffers(display, surface)
        }

        fun close() {
            EGL14.eglMakeCurrent(display, idle, idle, context)
            EGL14.eglDestroySurface(display, surface)
        }
    }

    /** Draws one frame into a picture [side] pixels square, at double size first so its edges come out smooth. */
    fun picture(f: Frame3D, side: Int): Bitmap? {
        standIn?.let { return it(f, side, side) }
        if (!start() || !EGL14.eglMakeCurrent(display, idle, idle, context)) return null
        val n = side * 2
        val ids = IntArray(3)
        GLES20.glGenFramebuffers(1, ids, 0); GLES20.glGenTextures(1, ids, 1); GLES20.glGenRenderbuffers(1, ids, 2)
        try {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[1])
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n, n, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, ids[2])
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, n, n)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, ids[0])
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, ids[1], 0)
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, ids[2])
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) return null
            render(f, n, n)
            val bytes = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, n, n, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bytes)
            bytes.position(0)
            val big = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(bytes) }
            // The graphics chip counts rows from the bottom.
            val flip = android.graphics.Matrix().apply { setScale(0.5f, -0.5f) }
            return Bitmap.createBitmap(big, 0, 0, n, n, flip, true).also { big.recycle() }
        } finally {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glDeleteFramebuffers(1, ids, 0); GLES20.glDeleteTextures(1, ids, 1); GLES20.glDeleteRenderbuffers(1, ids, 2)
        }
    }

    // ------------------------------------------------------------------ drawing

    private val proj = FloatArray(16); private val view = FloatArray(16); private val model = FloatArray(16)
    private val pv = FloatArray(16); private val mvp = FloatArray(16)

    private fun render(f: Frame3D, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glDepthMask(true)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        // The lens angle is for the shorter side, so tall and wide views both show the whole subject.
        val aspect = w / h.toFloat()
        val fovY = if (aspect >= 1f) f.lens else Math.toDegrees(2.0 * Math.atan(Math.tan(Math.toRadians(f.lens / 2.0)) / aspect)).toFloat()
        Matrix.perspectiveM(proj, 0, fovY, aspect, 1f, f.distance + 80f)
        val cy = f.lookY + f.distance * sin(f.pitch); val cz = f.distance * cos(f.pitch)
        Matrix.setLookAtM(view, 0, 0f, cy, cz, 0f, f.lookY, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(pv, 0, proj, 0, view, 0)
        // Sunlight turns with the island, so its painted shadows stay true; small things keep a fixed studio light.
        val lx = if (f.island) 0.52f else -0.42f; val ly = 0.76f; val lz = if (f.island) 0.39f else 0.50f
        val yawL = if (f.island) f.yaw else 0f
        val sun = floatArrayOf(lx * cos(yawL) + lz * sin(yawL), ly, -lx * sin(yawL) + lz * cos(yawL))
        val sl = sqrt(sun[0] * sun[0] + sun[1] * sun[1] + sun[2] * sun[2])

        if (f.island) drawWater(f)

        GLES20.glUseProgram(solid)
        GLES20.glUniform3f(u(solid, "uSun"), sun[0] / sl, sun[1] / sl, sun[2] / sl)
        GLES20.glUniform3f(u(solid, "uEye"), 0f, cy, cz)
        GLES20.glUniform1f(u(solid, "uDay"), f.day)
        GLES20.glUniform1f(u(solid, "uTime"), f.time)
        GLES20.glUniform1f(u(solid, "uWind"), f.sway)
        GLES20.glUniform1f(u(solid, "uSea"), if (f.island) 0f else -1000f)
        f.nodes.forEach { drawNode(it, f) }
        if (f.beam && f.day < 0.75f) drawBeam(f)
    }

    private fun drawNode(n: Node, f: Frame3D) {
        val mesh = meshes.getOrPut(n.key) { load(n.key) }
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, Math.toDegrees(f.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.translateM(model, 0, n.x, n.y, n.z)
        Matrix.rotateM(model, 0, Math.toDegrees(n.turn.toDouble()).toFloat(), 0f, 1f, 0f)
        if (n.tilt != 0f) Matrix.rotateM(model, 0, n.tilt, 1f, 0f, 0f)
        if (n.scale != 1f) Matrix.scaleM(model, 0, n.scale, n.scale, n.scale)
        Matrix.multiplyMM(mvp, 0, pv, 0, model, 0)
        GLES20.glUniformMatrix4fv(u(solid, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(u(solid, "uModel"), 1, false, model, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.buffer)
        attr(solid, "aPos", 3, Mesh.STRIDE, 0); attr(solid, "aNormal", 3, Mesh.STRIDE, 3)
        attr(solid, "aColor", 3, Mesh.STRIDE, 6); attr(solid, "aExtra", 2, Mesh.STRIDE, 9)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.count)
    }

    private fun drawWater(f: Frame3D) {
        GLES20.glUseProgram(water)
        GLES20.glDepthMask(false)
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, Math.toDegrees(f.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.multiplyMM(mvp, 0, pv, 0, model, 0)
        GLES20.glUniformMatrix4fv(u(water, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniform1f(u(water, "uDay"), f.day)
        GLES20.glUniform1f(u(water, "uTime"), f.time)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shoreMap)
        GLES20.glUniform1i(u(water, "uShore"), 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad)
        attr(water, "aPos", 2, 2, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDepthMask(true)
    }

    private fun drawBeam(f: Frame3D) {
        GLES20.glUseProgram(beam)
        GLES20.glDepthMask(false)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE)
        val lamp = MinicoyIsland.lighthouse
        repeat(2) { side ->
            Matrix.setIdentityM(model, 0)
            Matrix.rotateM(model, 0, Math.toDegrees(f.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.translateM(model, 0, lamp.x, lamp.y + MinicoyIsland.LAMP_HEIGHT, lamp.z)
            Matrix.rotateM(model, 0, f.time * 42f + side * 180f, 0f, 1f, 0f)
            Matrix.rotateM(model, 0, -7f, 0f, 0f, 1f)
            Matrix.multiplyMM(mvp, 0, pv, 0, model, 0)
            GLES20.glUniformMatrix4fv(u(beam, "uMvp"), 1, false, mvp, 0)
            GLES20.glUniform1f(u(beam, "uPower"), (1f - f.day / 0.75f) * 0.42f)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, cone)
            attr(beam, "aPos", 3, 4, 0); attr(beam, "aAlpha", 1, 4, 3)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, CONE * 3)
        }
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(true)
    }

    // ------------------------------------------------------------------ loading

    private fun load(key: String): Loaded {
        val mesh = when {
            key == "island" -> MinicoyIsland.build(roofs)
            key == "cloud" -> cloudMesh()
            key.startsWith("boat:") -> boatMesh(key.substringAfter(':').toInt(16))
            else -> { val (kind, tint) = key.split(':'); thingMesh(Thing.valueOf(kind), tint.toInt(16)) }
        }
        return Loaded(upload(mesh.data), mesh.count)
    }

    private fun upload(data: FloatArray): Int {
        val bytes = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
        bytes.asFloatBuffer().put(data)
        val id = IntArray(1)
        GLES20.glGenBuffers(1, id, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, bytes, GLES20.GL_STATIC_DRAW)
        return id[0]
    }

    /** How far each square of sea is from the beach, one texel per pixel-art square. */
    private fun shoreTexture(): Int {
        val n = 96
        val bytes = ByteBuffer.allocateDirect(n * n * 4)
        for (j in 0 until n) for (i in 0 until n) {
            val x = -24f + (i + 0.5f) * 48f / n; val z = -24f + (j + 0.5f) * 48f / n
            val out = (-MinicoyIsland.edge(x, z)).coerceIn(0f, 12f)
            val v = (out / 12f * 255f).toInt().toByte()
            bytes.put(v).put(v).put(v).put(-1)
        }
        bytes.position(0)
        val id = IntArray(1)
        GLES20.glGenTextures(1, id, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0])
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n, n, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bytes)
        for (p in listOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_NEAREST)
        for (p in listOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_CLAMP_TO_EDGE)
        return id[0]
    }

    private fun coneShape(): FloatArray {
        val out = ArrayList<Float>()
        val length = 34f; val r = 4.6f
        for (i in 0 until CONE) {
            val a0 = (2 * Math.PI * i / CONE).toFloat(); val a1 = (2 * Math.PI * (i + 1) / CONE).toFloat()
            out += listOf(0f, 0f, 0f, 1f, length, cos(a0) * r * 0.7f, sin(a0) * r, 0f, length, cos(a1) * r * 0.7f, sin(a1) * r, 0f)
        }
        return out.toFloatArray()
    }

    private val places = HashMap<Long, Int>()
    private fun u(program: Int, name: String) = places.getOrPut(program.toLong() * 1000003L + name.hashCode()) { GLES20.glGetUniformLocation(program, name) }
    private fun attr(program: Int, name: String, size: Int, stride: Int, offset: Int) {
        val at = places.getOrPut(program.toLong() * 1000003L + name.hashCode()) { GLES20.glGetAttribLocation(program, name) }
        if (at < 0) return
        GLES20.glEnableVertexAttribArray(at)
        GLES20.glVertexAttribPointer(at, size, GLES20.GL_FLOAT, false, stride * 4, offset * 4)
    }

    private fun program(vertex: String, fragment: String): Int {
        fun shader(type: Int, code: String): Int {
            val id = GLES20.glCreateShader(type)
            GLES20.glShaderSource(id, code); GLES20.glCompileShader(id)
            val ok = IntArray(1); GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { GLES20.glGetShaderInfoLog(id) }
            return id
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vertex)); GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fragment))
        GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { GLES20.glGetProgramInfoLog(p) }
        return p
    }

    private const val PRECISION = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
"""

    private const val SOLID_VERTEX = """
uniform mat4 uMvp; uniform mat4 uModel; uniform float uTime; uniform float uWind;
attribute vec3 aPos; attribute vec3 aNormal; attribute vec3 aColor; attribute vec2 aExtra;
varying vec3 vNormal; varying vec3 vWorld; varying vec3 vColor; varying float vGlow; varying float vHeight;
void main() {
  vec3 p = aPos;
  float s = aExtra.y * uWind;
  p.x += s * (0.20 * sin(uTime * 1.7 + aPos.x * 0.5 + aPos.z * 0.3) + 0.06 * sin(uTime * 4.3 + aPos.z * 2.0));
  p.z += s * 0.14 * cos(uTime * 1.3 + aPos.z * 0.6);
  p.y += s * 0.09 * sin(uTime * 2.3 + aPos.x * 1.3 + aPos.z);
  vec4 w = uModel * vec4(p, 1.0);
  vWorld = w.xyz; vHeight = w.y;
  vNormal = (uModel * vec4(aNormal, 0.0)).xyz;
  vColor = aColor; vGlow = aExtra.x;
  gl_Position = uMvp * vec4(p, 1.0);
}"""

    private const val SOLID_FRAGMENT = PRECISION + """
uniform vec3 uSun; uniform vec3 uEye; uniform float uDay; uniform float uSea;
varying vec3 vNormal; varying vec3 vWorld; varying vec3 vColor; varying float vGlow; varying float vHeight;
void main() {
  if (vHeight < uSea) discard;
  vec3 n = normalize(vNormal);
  vec3 v = normalize(uEye - vWorld);
  if (dot(n, v) < 0.0) n = -n;
  float hemi = n.y * 0.5 + 0.5;
  float night = 1.0 - uDay;
  vec3 ambient = mix(vec3(0.50, 0.47, 0.44), vec3(0.72, 0.80, 0.90), hemi) * uDay + mix(vec3(0.07, 0.11, 0.21), vec3(0.22, 0.32, 0.54), hemi) * night;
  vec3 sun = vec3(0.52, 0.46, 0.34) * uDay + vec3(0.13, 0.19, 0.30) * night;
  float lit = max(0.0, (dot(n, uSun) + 0.18) / 1.18);
  vec3 c = vColor * (ambient + sun * lit);
  float rim = pow(1.0 - max(0.0, dot(n, v)), 3.0);
  c += rim * 0.10 * vec3(0.85, 0.9, 1.0) * (uDay + 0.6 * night);
  vec3 h = normalize(uSun + v);
  c += pow(max(0.0, dot(n, h)), 36.0) * 0.16 * (uDay + 0.3 * night);
  c = mix(c, vColor * 1.12, vGlow * (0.45 + 0.55 * night));
  gl_FragColor = vec4(min(c, 1.0), 1.0);
}"""

    private const val WATER_VERTEX = """
uniform mat4 uMvp; attribute vec2 aPos; varying vec2 vAt;
void main() { vAt = aPos / 48.0 + 0.5; gl_Position = uMvp * vec4(aPos.x, 0.0, aPos.y, 1.0); }"""

    // The sea around the island: the same pixel waves as the beach, square by square, fading into it.
    private const val WATER_FRAGMENT = PRECISION + """
uniform sampler2D uShore; uniform float uTime; uniform float uDay; varying vec2 vAt;
float noise(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
  vec2 cell = floor(vAt * 96.0);
  float d = texture2D(uShore, (cell + 0.5) / 96.0).r * 12.0;
  float grain = noise(cell);
  float edge = d + (grain - 0.5) * 1.6;
  float a = edge < 3.4 ? 0.95 : edge < 5.2 ? 0.62 : edge < 7.0 ? 0.30 : edge < 8.4 ? 0.10 : 0.0;
  vec3 day = edge < 1.4 ? vec3(0.72, 0.95, 0.90) : edge < 3.4 ? vec3(0.47, 0.88, 0.85) : vec3(0.30, 0.78, 0.81);
  vec3 dark = edge < 1.4 ? vec3(0.08, 0.42, 0.55) : edge < 3.4 ? vec3(0.05, 0.31, 0.44) : vec3(0.04, 0.24, 0.37);
  vec3 c = mix(dark, day, uDay);
  float roll = fract(d / 5.4 + uTime * 0.17 + 0.05 * sin(cell.x * 0.35 + cell.y * 0.27));
  bool foam = (d < 5.0 && roll > 0.87 && noise(cell + floor(uTime * 1.6)) > 0.26) || (d < 0.55 && sin(uTime * 1.2 + cell.x * 0.3 + cell.y * 0.22) > -0.2);
  if (foam) { c = mix(vec3(0.61, 0.98, 1.0), vec3(1.0), uDay); a = max(a, 0.95 - d * 0.10); }
  gl_FragColor = vec4(c * a, a);
}"""

    private const val BEAM_VERTEX = """
uniform mat4 uMvp; attribute vec3 aPos; attribute float aAlpha; varying float vAlpha;
void main() { vAlpha = aAlpha; gl_Position = uMvp * vec4(aPos, 1.0); }"""

    private const val BEAM_FRAGMENT = PRECISION + """
uniform float uPower; varying float vAlpha;
void main() { gl_FragColor = vec4(vec3(1.0, 0.92, 0.68) * vAlpha * vAlpha * uPower, 0.0); }"""
}
