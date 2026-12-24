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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.minicoy.connect.R
import com.minicoy.connect.ui.motion.KineticText
import com.minicoy.connect.ui.motion.RiseText
import com.minicoy.connect.ui.motion.rememberReduceMotion
import com.minicoy.connect.ui.sea.lagoonWater
import com.minicoy.connect.ui.theme.LocalDarkTheme
import com.minicoy.connect.ui.three.IslandStage
import com.minicoy.connect.ui.three.Spin
import com.minicoy.connect.ui.three.islandReady
import com.minicoy.connect.ui.three.spinnable
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Must match splash_bg, the colour of the system launch screen. */
private val Deep = Color(0xFF062330)

/**
 * Opening scene. The logo rises out of the system launch screen, turns over in 3D and becomes the
 * real Minicoy, which settles in the calm lagoon. When the app is ready the scene comes a little
 * closer and clears, leaving the first page.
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
    val leave = remember { Animatable(0f) }
    var minDone by remember { mutableStateOf(false) }
    val spin = remember { Spin(yaw = 0.05f, drift = 0.30f, rest = 0.34f) }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - leave.value; val s = 1f + 0.08f * leave.value; scaleX = s; scaleY = s }
            .semantics { contentDescription = "Minicoy Connect is starting" }
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        LaunchedEffect(Unit) {
            if (reduce) { dawn.snapTo(1f); logo.snapTo(1f); delay(500); minDone = true; return@LaunchedEffect }
            launch { logo.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 140f)) }
            launch { delay(120); dawn.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
            delay(if (firstTime) 700 else 420)
            // Turn over only once the island is ready to be on the other side.
            withTimeoutOrNull(1100) { while (!islandReady()) delay(16) }
            launch { flip.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
            delay(330)
            drop.animateTo(0f, spring(dampingRatio = 0.46f, stiffness = 130f))
            delay(if (firstTime) 900 else 60)
            minDone = true
        }
        LaunchedEffect(minDone, ready) {
            if (!minDone || !ready) return@LaunchedEffect
            leave.animateTo(1f, tween(if (reduce) 200 else 420, easing = FastOutSlowInEasing))
            onFinished()
        }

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
        // The logo on its way round.
        if (flip.value < 0.5f || reduce) Image(
            painterResource(R.drawable.logo_art), contentDescription = null,
            modifier = Modifier.zIndex(1f).align(Alignment.Center).size(200.dp).graphicsLayer {
                // Starts at the system splash icon's size so the hand-over doesn't jump.
                val s = lerp(152f / 200f, 1f, logo.value) * (1f + 0.10f * sin(flip.value * PI.toFloat()))
                scaleX = s; scaleY = s
                cameraDistance = 14f
                rotationY = (flip.value * 2f).coerceAtMost(1f) * 90f
                translationY = flip.value * size.height * 0.22f
            },
        )
    }
}

/** A repeatable random number from 0 to 1. */
private fun hash01(x: Int, y: Int): Float {
    var h = x * 374761393 + y * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
}

private val stars = List(54) { i -> floatArrayOf(hash01(i, 11), hash01(i, 37), 0.6f + hash01(i, 71) * 1.2f) }

/** Deep launch colour opening into a lagoon morning, or a night full of stars. */
private fun DrawScope.drawSky(p: Float, dark: Boolean) {
    drawRect(Deep)
    val sky = if (dark) listOf(Color(0xFF04101F), Color(0xFF0A2A4A), Color(0xFF12506E)) else listOf(Color(0xFF1C8FCB), Color(0xFF5CC4E6), Color(0xFFFFE9BF))
    drawRect(Brush.verticalGradient(sky, endY = size.height * 0.68f), alpha = p)
    val water = size.height * 0.64f
    val sun = Offset(size.width * 0.78f, size.height * lerp(0.44f, 0.36f, p))
    val r = size.width * 0.075f
    val body = if (dark) Color(0xFFF4F1DC) else Color(0xFFFFF3C4)
    drawCircle(Brush.radialGradient(listOf(body.copy(alpha = 0.55f), Color.Transparent), sun, r * 4.5f), r * 4.5f, sun, alpha = p)
    drawCircle(body, r, sun, alpha = p)
    drawRect(Brush.verticalGradient(lagoonWater(dark), water, size.height), Offset(0f, water), Size(size.width, size.height - water), alpha = p)
    if (dark) stars.forEach { (x, y, s) -> drawCircle(Color.White, s.dp.toPx(), Offset(x * size.width, y * size.height * 0.55f), alpha = p * (0.35f + 0.5f * ((x * 7f) % 1f))) }
    else repeat(3) { i ->
        val x = size.width * (0.18f + i * 0.24f) + p * 26.dp.toPx() * (i + 1); val y = size.height * (0.31f + 0.035f * i); val s = (9 - i * 2).dp.toPx()
        val wing = Path().apply { moveTo(x - s, y); quadraticTo(x - s * 0.45f, y - s * 0.6f, x, y); quadraticTo(x + s * 0.45f, y - s * 0.6f, x + s, y) }
        drawPath(wing, Color.White, alpha = p * 0.9f, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
    }
}
