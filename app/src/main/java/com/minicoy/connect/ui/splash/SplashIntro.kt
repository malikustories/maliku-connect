package com.minicoy.connect.ui.splash

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.minicoy.connect.R
import com.minicoy.connect.ui.motion.KineticText
import com.minicoy.connect.ui.motion.Motion
import com.minicoy.connect.ui.motion.RiseText
import com.minicoy.connect.ui.motion.rememberReduceMotion
import com.minicoy.connect.ui.sea.SeaPainter
import com.minicoy.connect.ui.sea.SeaPixel
import com.minicoy.connect.ui.sea.ShoreEngine
import com.minicoy.connect.ui.sea.hash01
import com.minicoy.connect.ui.sea.shorePalette
import com.minicoy.connect.ui.theme.LocalDarkTheme
import com.minicoy.connect.ui.three.IslandStage
import com.minicoy.connect.ui.three.Spin
import com.minicoy.connect.ui.three.islandReady
import com.minicoy.connect.ui.three.spinnable
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Must match splash_bg, the colour of the system launch screen. */
private val Deep = Color(0xFF062330)

/** What the big wave is doing at the end. */
private enum class Wash { None, Rising, Draining }

/**
 * Opening scene. The logo rises out of the system launch screen, turns over in 3D and becomes the
 * real Minicoy, which drops into the sea with a splash. When the app is ready one big pixel wave
 * covers the screen and drains away, leaving the first page with the same sea at its foot.
 */
@Composable
fun SplashIntro(ready: Boolean, onFinished: () -> Unit) {
    val context = LocalContext.current
    val reduce = rememberReduceMotion()
    val dark = LocalDarkTheme.current
    val firstTime = remember {
        val prefs = context.getSharedPreferences("intro", Context.MODE_PRIVATE)
        val first = !prefs.getBoolean("seen", false)
        prefs.edit().putBoolean("seen", true).apply()
        first
    }
    val dawn = remember { Animatable(0f) }
    val logo = remember { Animatable(0f) }
    val flip = remember { Animatable(0f) }
    val drop = remember { Animatable(1f) }
    val wash = remember { Animatable(0f) }
    var phase by remember { mutableStateOf(Wash.None) }
    var minDone by remember { mutableStateOf(false) }
    val spin = remember { Spin(yaw = 0.05f, drift = 0.30f, rest = 0.34f) }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .semantics { contentDescription = "Minicoy Connect is starting" }
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        val pixel = with(LocalDensity.current) { SeaPixel.toPx() }.roundToInt().coerceAtLeast(1)
        val cols = ceil(constraints.maxWidth / pixel.toFloat()).toInt().coerceIn(1, 420)
        val rows = ceil(constraints.maxHeight / pixel.toFloat()).toInt().coerceIn(1, 520)
        val calm = rows * 0.36f
        val engine = remember(cols, rows) { ShoreEngine(cols, rows).also { it.level = calm; it.swell = 5f; repeat(30) { _ -> it.step(0.05f) } } }
        val painter = remember(cols, rows) { SeaPainter(cols, rows) }
        val palette = remember(dark) { shorePalette(dark, Deep, wet = false) }
        var sea by remember { mutableStateOf<ImageBitmap?>(null) }

        LaunchedEffect(engine) {
            if (reduce) return@LaunchedEffect
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val gone = (now - last) / 1_000_000_000f
                // Gentle while it waits, every frame once the big wave runs.
                if (phase == Wash.None && gone < 0.045f) continue
                last = now
                val w = wash.value
                sea = withContext(Dispatchers.Default) {
                    synchronized(engine) {
                        engine.level = when (phase) { Wash.None -> calm; Wash.Rising -> lerp(calm, rows * 1.14f, w); Wash.Draining -> lerp(rows * 1.14f, -rows * 0.06f, w) }
                        engine.step(gone.coerceAtMost(0.05f))
                        painter.paint(engine, palette)
                    }
                }
            }
        }
        LaunchedEffect(Unit) {
            if (reduce) { dawn.snapTo(1f); logo.snapTo(1f); delay(500); minDone = true; return@LaunchedEffect }
            launch { logo.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 140f)) }
            launch { delay(120); dawn.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
            delay(if (firstTime) 700 else 420)
            // Turn over only once the island is ready to be on the other side.
            withTimeoutOrNull(1100) { while (!islandReady()) delay(16) }
            launch { flip.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
            delay(330)
            drop.animateTo(0f, spring(dampingRatio = 0.46f, stiffness = 130f), initialVelocity = 0f) {
                // The moment it first touches the water.
                if (value < 0.02f && velocity < -0.5f) synchronized(engine) { engine.poke(cols / 2f, calm - 6f, 3.2f); engine.poke(cols * 0.32f, calm - 4f, 1.6f); engine.poke(cols * 0.68f, calm - 4f, 1.6f) }
            }
            delay(if (firstTime) 900 else 60)
            minDone = true
        }
        LaunchedEffect(minDone, ready) {
            if (!minDone || !ready) return@LaunchedEffect
            if (reduce) { wash.animateTo(1f, tween(200)); onFinished(); return@LaunchedEffect }
            phase = Wash.Rising
            wash.animateTo(1f, tween(430, easing = FastOutSlowInEasing))
            wash.snapTo(0f); phase = Wash.Draining
            wash.animateTo(1f, tween(620, easing = Motion.EaseSwap))
            onFinished()
        }

        if (phase != Wash.Draining) {
            val h = maxHeight
            Canvas(Modifier.fillMaxSize()) { drawSky(dawn.value, dark) }
            Column(Modifier.fillMaxWidth().offset(y = h * 0.13f), horizontalAlignment = Alignment.CenterHorizontally) {
                KineticText("Minicoy Connect", MaterialTheme.typography.displaySmall, Color.White, startDelay = if (firstTime) 900 else 480)
                Spacer(Modifier.height(4.dp))
                RiseText("Maliku, together", MaterialTheme.typography.titleMedium, Color.White.copy(alpha = 0.88f), delayMillis = if (firstTime) 1500 else 850)
            }
            val stage = minOf(maxWidth * 1.04f, h * 0.56f)
            if (flip.value > 0.42f && !reduce) Box(Modifier.zIndex(1f).align(Alignment.TopCenter).offset(y = h * 0.67f - stage * 0.60f).requiredSize(stage).graphicsLayer {
                val q = ((flip.value - 0.5f) * 2f).coerceIn(0f, 1f)
                cameraDistance = 14f
                rotationY = (1f - q) * -90f
                translationY = -drop.value * size.height * 0.16f
                alpha = if (q > 0f) 1f else 0f
            }) { IslandStage(spin, if (dark) 0f else 1f, Modifier.fillMaxSize().spinnable(spin), distance = 72f, lookY = 3.2f, clouds = false) }
        }
        sea?.let { img -> Canvas(Modifier.fillMaxSize().zIndex(if (phase == Wash.None) 0f else 2f).graphicsLayer { alpha = if (phase == Wash.None) dawn.value else 1f }) {
            drawImage(img, dstOffset = IntOffset(0, size.height.roundToInt() - img.height * pixel), dstSize = IntSize(img.width * pixel, img.height * pixel), filterQuality = FilterQuality.None)
        } }
        // The logo on its way round.
        if (phase == Wash.None && (flip.value < 0.5f || reduce)) Image(
            painterResource(R.drawable.logo_art), contentDescription = null,
            modifier = Modifier.zIndex(1f).align(Alignment.Center).size(200.dp).graphicsLayer {
                // Starts at the system splash icon's size so the hand-over doesn't jump.
                val s = lerp(152f / 200f, 1f, logo.value) * (1f + 0.10f * sin(flip.value * PI.toFloat()))
                scaleX = s; scaleY = s
                cameraDistance = 14f
                rotationY = (flip.value * 2f).coerceAtMost(1f) * 90f
                translationY = flip.value * size.height * 0.22f
                alpha = if (reduce) 1f - wash.value else 1f
            },
        )
    }
}

private val stars = List(54) { i -> floatArrayOf(hash01(i, 11), hash01(i, 37), 0.6f + hash01(i, 71) * 1.2f) }

/** Deep launch colour opening into a lagoon morning, or a night full of stars. */
private fun DrawScope.drawSky(p: Float, dark: Boolean) {
    drawRect(Deep)
    val sky = if (dark) listOf(Color(0xFF04101F), Color(0xFF0A2A4A), Color(0xFF12506E)) else listOf(Color(0xFF1C8FCB), Color(0xFF5CC4E6), Color(0xFFFFE9BF))
    drawRect(Brush.verticalGradient(sky, endY = size.height * 0.68f), alpha = p)
    val sun = Offset(size.width * 0.78f, size.height * lerp(0.44f, 0.36f, p))
    val r = size.width * 0.075f
    val body = if (dark) Color(0xFFF4F1DC) else Color(0xFFFFF3C4)
    drawCircle(Brush.radialGradient(listOf(body.copy(alpha = 0.55f), Color.Transparent), sun, r * 4.5f), r * 4.5f, sun, alpha = p)
    drawCircle(body, r, sun, alpha = p)
    if (dark) stars.forEach { (x, y, s) -> drawCircle(Color.White, s.dp.toPx(), Offset(x * size.width, y * size.height * 0.55f), alpha = p * (0.35f + 0.5f * ((x * 7f) % 1f))) }
    else repeat(3) { i ->
        val x = size.width * (0.18f + i * 0.24f) + p * 26.dp.toPx() * (i + 1); val y = size.height * (0.31f + 0.035f * i); val s = (9 - i * 2).dp.toPx()
        val wing = Path().apply { moveTo(x - s, y); quadraticTo(x - s * 0.45f, y - s * 0.6f, x, y); quadraticTo(x + s * 0.45f, y - s * 0.6f, x + s, y) }
        drawPath(wing, Color.White, alpha = p * 0.9f, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
    }
}
