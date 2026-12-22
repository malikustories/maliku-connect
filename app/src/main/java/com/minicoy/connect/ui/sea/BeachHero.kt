package com.minicoy.connect.ui.sea

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.motion.Toy
import com.minicoy.connect.ui.motion.ToyKind
import com.minicoy.connect.ui.motion.ToyWorld
import com.minicoy.connect.ui.motion.drawToy
import com.minicoy.connect.ui.motion.rememberReduceMotion
import com.minicoy.connect.ui.theme.LocalDarkTheme
import com.minicoy.connect.ui.three.IslandStage
import com.minicoy.connect.ui.three.Spin
import com.minicoy.connect.ui.three.spinOnce
import com.minicoy.connect.ui.weather.Sky
import com.minicoy.connect.ui.weather.SkyScene
import java.time.LocalTime
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 1 in full daylight, 0 at night, easing through dawn and dusk on Minicoy's clock. */
fun daylightNow(): Float {
    val now = LocalTime.now(java.time.ZoneId.of("Asia/Kolkata"))
    val h = now.hour + now.minute / 60f
    return if (h < 12f) smooth((h - 5.6f) / 1.3f) else 1f - smooth((h - 17.7f) / 1.3f)
}

/** The live part of the beach scene, so a form can shake it. */
class Beach {
    internal val toys = ToyWorld(360f, 300f)
    internal var sea: ShoreEngine? = null
    val spin = Spin(yaw = 0.35f, drift = 0.16f, rest = 0.34f)

    /** A small thump under the sand: everything lying on it hops. */
    fun thump(power: Float = 46f) {
        toys.kick(toys.w / 2f, toys.h + 60f, power)
        sea?.let { synchronized(it) { it.surge(power * 0.35f) } }
    }
}

/**
 * Minicoy's real sky, the pixel sea, the island standing in it in 3D, and beach toys lying on the
 * sand. Spin the island, pick a toy up and throw it, tilt the phone and they roll. The bottom edge
 * is dry sand in the page colour, so whatever follows below looks like part of the beach.
 */
@Composable
fun BeachHero(beach: Beach, sky: Sky, isDay: Boolean, modifier: Modifier = Modifier, toys: List<ToyKind> = ToyKind.entries, waterline: Float = 0.60f) {
    val page = MaterialTheme.colorScheme.background
    val dark = LocalDarkTheme.current
    val still = rememberReduceMotion()
    val haptics = LocalHapticFeedback.current
    val light = remember { daylightNow() }
    val palette = remember(isDay, page) { shorePalette(!isDay, page) }
    BoxWithConstraints(modifier.clipToBounds().semantics { contentDescription = "Minicoy island in the lagoon" }) {
        val w = maxWidth.value; val h = maxHeight.value
        val pixel = with(LocalDensity.current) { SeaPixel.toPx() }.roundToInt().coerceAtLeast(1)
        val seaTop = h * waterline
        val cols = ceil(constraints.maxWidth / pixel.toFloat()).toInt().coerceIn(1, 420)
        val rows = ceil(constraints.maxHeight * (1f - waterline) / pixel).toInt().coerceIn(1, 260)
        val engine = remember(cols, rows) {
            ShoreEngine(cols, rows, seaOnTop = true).also { e ->
                e.level = rows - 13f; e.swell = 4.2f; beach.sea = e
                repeat(40) { e.step(0.05f) }
            }
        }
        val painter = remember(cols, rows) { SeaPainter(cols, rows) }
        var sea by remember { mutableStateOf<ImageBitmap?>(null) }
        val frame = remember { mutableLongStateOf(0L) }

        remember(w, h) {
            val world = beach.toys
            world.w = w; world.h = h
            world.floor = { h - 7f }
            world.onThud = { x, v -> synchronized(engine) { engine.poke(x / SeaPixel.value, engine.lineAt((x / SeaPixel.value).toInt()) - 1f, (v / 260f).coerceIn(0.1f, 0.7f)) } }
            if (world.toys.isEmpty()) toys.forEachIndexed { i, k ->
                val r = when (k) { ToyKind.Ball -> 21f; ToyKind.Buoy -> 20f; ToyKind.Coconut -> 14f; ToyKind.Turtle -> 16f; else -> 14f }
                world.toys += Toy(k, w * (0.10f + 0.80f * ((i * 0.618f + 0.1f) % 1f)), -40f - i * 58f, r).also { it.vx = (i % 3 - 1) * 26f; it.spin = (i % 5 - 2) * 1.7f }
            }
            if (still) repeat(500) { world.step(0.03f) }
            0
        }
        TiltGravity(beach.toys, !still)

        LaunchedEffect(engine, palette, still) {
            var last = withFrameNanos { it }
            var seaDue = 1f
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                if (!still || beach.toys.toys.any { it.held }) beach.toys.step(dt)
                frame.longValue = now
                seaDue += dt
                if (seaDue >= 0.045f && (!still || sea == null)) {
                    val step = seaDue.coerceAtMost(0.06f); seaDue = 0f
                    sea = withContext(Dispatchers.Default) { synchronized(engine) { engine.step(step); painter.paint(engine, palette) } }
                }
            }
        }

        SkyScene(sky, isDay, Modifier.fillMaxSize()) { }
        Canvas(Modifier.fillMaxSize()) {
            val top = seaTop.dp.toPx()
            drawRect(page, Offset(0f, top), Size(size.width, size.height - top))
            sea?.let { drawImage(it, dstOffset = IntOffset(0, top.roundToInt()), dstSize = IntSize(it.width * pixel, it.height * pixel), filterQuality = FilterQuality.None) }
            drawGulls((frame.longValue % 3_600_000_000_000L) / 1_000_000_000f, seaTop.dp.toPx(), if (isDay) 0.9f else 0.35f)
        }
        // The island's own beach line sits on the sea; its size follows the space there is.
        val stageH = minOf(h * 1.02f, w * 0.98f)
        IslandStage(beach.spin, if (isDay) maxOf(light, 0.75f) else 0f, Modifier.fillMaxWidth().height(stageH.dp).offset(y = (seaTop + h * 0.06f - stageH * 0.60f).dp), distance = 74f, lookY = 3.2f, clouds = false)
        Canvas(
            Modifier.fillMaxSize().pointerInput(beach) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val k = density
                    val toy = beach.toys.grab(down.position.x / k, down.position.y / k)
                    if (toy != null) {
                        down.consume()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        try { drag(down.id) { c -> beach.toys.drag(toy, c.position.x / k, c.position.y / k); c.consume() } } finally { beach.toys.release(toy) }
                    } else {
                        val y = down.position.y / k
                        if (y > seaTop) synchronized(engine) { engine.poke(down.position.x / pixel, (down.position.y - seaTop * k) / pixel, 1.6f) }
                        if (y > h - 34f) beach.thump(70f)
                        spinOnce(beach.spin, down, size.width.toFloat()) { haptics.performHapticFeedback(HapticFeedbackType.ContextClick) }
                    }
                }
            },
        ) {
            frame.longValue
            beach.toys.toys.forEach { t ->
                val at = Offset(t.x.dp.toPx(), t.y.dp.toPx()); val r = t.r.dp.toPx()
                val gap = (beach.toys.floor(t.x) - t.r - t.y).coerceAtLeast(0f)
                val near = (1f - gap / 130f).coerceIn(0f, 1f)
                if (near > 0f) drawOval(Color(0xFF082C40).copy(alpha = (if (dark) 0.45f else 0.18f) * near), Offset(at.x - r * (0.6f + 0.5f * near), beach.toys.floor(t.x).dp.toPx() - r * 0.16f), Size(r * (1.2f + near), r * 0.34f))
                drawToy(t.kind, at, r, t.angle, night = false)
            }
        }
    }
}

private fun DrawScope.drawGulls(t: Float, horizon: Float, alpha: Float) {
    repeat(4) { i ->
        val span = size.width + 160f
        val x = ((t * (26f + i * 9f) + i * 260f) % span) - 80f
        val y = horizon * (0.20f + 0.11f * i) + sin(t * 1.3f + i) * 7.dp.toPx()
        val flap = sin(t * 6.5f + i * 2f) * 3.4.dp.toPx(); val s = (8 - i).dp.toPx()
        val wing = Path().apply { moveTo(x - s, y - flap); quadraticTo(x - s * 0.45f, y - s * 0.45f, x, y); quadraticTo(x + s * 0.45f, y - s * 0.45f, x + s, y - flap) }
        drawPath(wing, Color.White, alpha = alpha, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Tipping the phone tips the beach: toys roll to the low side. */
@Composable
private fun TiltGravity(world: ToyWorld, on: Boolean) {
    val context = LocalContext.current
    DisposableEffect(world, on) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                world.gx += (-e.values[0] * 34f - world.gx) * 0.25f
                world.gy += ((e.values[1] * 55f).coerceIn(240f, 620f) - world.gy) * 0.25f
            }
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
        }
        world.gx = 0f; world.gy = 520f
        if (on && sensor != null) sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sensors?.unregisterListener(listener) }
    }
}
