package com.minicoy.connect.ui.splash

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.minicoy.connect.R
import com.minicoy.connect.ui.motion.Aqua
import com.minicoy.connect.ui.motion.KineticText
import com.minicoy.connect.ui.motion.Motion
import com.minicoy.connect.ui.motion.RiseText
import com.minicoy.connect.ui.motion.rememberReduceMotion
import com.minicoy.connect.ui.motion.rememberSceneTime
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private val Deep = Color(0xFF062330)
private val DeepLight = Color(0xFF0C4A55)

// Where things sit in the logo art, as fractions of its width/height.
private val Lamp = Offset(0.598f, 0.395f)
private val MoonCentre = Offset(0.414f, 0.467f)
private const val CORNER = 0.19f

/**
 * Animated intro over the app while it starts: the logo springs up out of the system splash, the
 * lighthouse beam sweeps, gulls cross the moon, light glitters on the water, and the name types in.
 * It stays until the app knows who's signed in, then zooms away.
 */
@Composable
fun SplashIntro(ready: Boolean, onFinished: () -> Unit) {
    val context = LocalContext.current
    val reduce = rememberReduceMotion()
    val time = rememberSceneTime()
    val enter = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    var minDone by remember { mutableStateOf(false) }
    val firstTime = remember {
        val prefs = context.getSharedPreferences("intro", Context.MODE_PRIVATE)
        val first = !prefs.getBoolean("seen", false)
        prefs.edit().putBoolean("seen", true).apply()
        first
    }

    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 120f)) }
    LaunchedEffect(Unit) {
        delay(if (reduce) 500 else if (firstTime) 2800 else 1700)
        minDone = true
    }
    LaunchedEffect(minDone, ready) {
        if (minDone && ready) {
            exit.animateTo(1f, tween(if (reduce) 200 else 600, easing = Motion.EaseSmooth))
            onFinished()
        }
    }

    Box(
        Modifier.fillMaxSize()
            .semantics { contentDescription = "Minicoy Connect is starting" }
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .graphicsLayer { alpha = 1f - exit.value }
            .drawBehind { drawBackdrop(time.value, enter.value) },
        contentAlignment = Alignment.Center,
    ) {
        // The logo shrinks on short screens (landscape) so the name below it always fits.
        val logoSize = minOf(220, (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.42f).toInt()).dp
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                Modifier.size(logoSize).graphicsLayer {
                    // Starts at the system splash icon size (156dp) so the hand-over doesn't jump.
                    val s = lerp(156f / 220f, 1f, enter.value) * (1f + 0.14f * exit.value)
                    scaleX = s; scaleY = s
                    alpha = enter.value.coerceIn(0f, 1f)
                },
            ) {
                Image(painterResource(R.drawable.logo_art), contentDescription = null, modifier = Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize()) { drawLogoLife(time.value) }
            }
            Spacer(Modifier.height(if (logoSize < 200.dp) 16.dp else 36.dp))
            KineticText(
                "Minicoy Connect",
                MaterialTheme.typography.headlineLarge,
                Color.White,
                startDelay = if (firstTime) 700 else 350,
            )
            Spacer(Modifier.height(4.dp))
            RiseText(
                "Maliku, together",
                MaterialTheme.typography.bodyLarge,
                Color.White.copy(alpha = 0.72f),
                delayMillis = if (firstTime) 1300 else 750,
            )
        }
    }
}

private val sparkles = List(28) { i -> floatArrayOf((i * 0.618f) % 1f, (i * 0.381f) % 1f, 0.02f + (i % 5) * 0.012f, 1f + (i % 3) * 0.8f) }

private fun DrawScope.drawBackdrop(t: Float, enter: Float) {
    val c = Offset(size.width / 2, size.height / 2 - 40.dp.toPx())
    drawRect(Brush.radialGradient(listOf(DeepLight, Deep), c, size.maxDimension * 0.7f))
    // Sparkles drifting up like plankton light
    sparkles.forEach { (x, y, speed, r) ->
        val p = (y + t * speed) % 1f
        val a = 0.35f * sin(PI.toFloat() * p) * (0.6f + 0.4f * sin(t * 2f + x * 9f))
        drawCircle(Aqua.copy(alpha = a.coerceIn(0f, 1f)), r.dp.toPx(), Offset(x * size.width, size.height * (1f - p)))
    }
    // Water ripples spreading out from the logo
    val base = 110.dp.toPx()
    repeat(3) { i ->
        val p = ((t / 2.6f) + i / 3f) % 1f
        val r = base * (0.9f + 1.6f * p)
        drawCircle(Aqua.copy(alpha = 0.28f * (1f - p) * enter.coerceIn(0f, 1f)), r, c, style = Stroke(1.5.dp.toPx()))
    }
}

/** Motion layered on top of the still logo art, clipped to its rounded square. */
private fun DrawScope.drawLogoLife(t: Float) {
    val w = size.width; val h = size.height
    val clip = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(w * CORNER))) }
    clipPath(clip) {
        // Moon breathing
        val moon = Offset(MoonCentre.x * w, MoonCentre.y * h)
        val breathe = 0.5f + 0.5f * sin(t * 2f * PI.toFloat() / 4f)
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.18f * breathe), Color.Transparent), moon, w * 0.5f),
            w * 0.5f, moon,
        )
        // Lighthouse beam: a slow 3D sweep, brightest when it faces us
        val lamp = Offset(Lamp.x * w, Lamp.y * h)
        val theta = t * 1.6f
        val reach = cos(theta)
        val facing = (1f - abs(reach)).pow(4)
        val len = w * 0.9f * reach
        if (abs(len) > 2f) {
            val spread = h * 0.11f * abs(reach)
            val beam = Path().apply {
                moveTo(lamp.x, lamp.y - 2.dp.toPx()); lineTo(lamp.x + len, lamp.y - spread)
                lineTo(lamp.x + len, lamp.y + spread); lineTo(lamp.x, lamp.y + 2.dp.toPx()); close()
            }
            drawPath(
                beam,
                Brush.horizontalGradient(
                    listOf(Color(1f, 0.97f, 0.8f, 0.55f), Color.Transparent),
                    startX = lamp.x, endX = lamp.x + len,
                ),
            )
        }
        val glowR = w * (0.035f + 0.09f * facing)
        drawCircle(
            Brush.radialGradient(listOf(Color(1f, 0.98f, 0.85f, 0.75f + 0.25f * facing), Color.Transparent), lamp, glowR),
            glowR, lamp,
        )
        // Glitter on the water
        repeat(7) { i ->
            val y = h * (0.845f + i * 0.02f)
            val x = w * (0.42f + 0.12f * sin(t * (0.7f + i * 0.13f) + i * 1.3f))
            val a = 0.5f * (0.5f + 0.5f * sin(t * 3f + i * 2.1f))
            val half = w * (0.025f + 0.012f * (i % 3))
            drawLine(Color.White.copy(alpha = a), Offset(x - half, y), Offset(x + half, y), 1.6.dp.toPx(), StrokeCap.Round)
        }
        // Gulls gliding across the sky, wings flapping
        repeat(3) { i ->
            val p = ((t / 7f) + i * 0.33f) % 1f
            val x = w * (-0.1f + 1.2f * p)
            val y = h * (0.12f + 0.07f * i) + sin(t * 1.3f + i) * h * 0.012f
            val span = w * (0.035f - i * 0.006f)
            val flap = sin(t * 7f + i * 1.7f) * span * 0.45f
            val gull = Path().apply {
                moveTo(x - span, y - flap)
                quadraticTo(x - span * 0.45f, y - span * 0.35f, x, y)
                quadraticTo(x + span * 0.45f, y - span * 0.35f, x + span, y - flap)
            }
            drawPath(gull, Color.White.copy(alpha = 0.9f), style = Stroke(max(1.2.dp.toPx(), span * 0.12f), cap = StrokeCap.Round))
        }
        // Glossy light sweep across the badge every few seconds
        val sweep = ((t - 0.8f) / 3.2f) % 1f
        if (t > 0.8f && sweep < 0.35f) {
            val sx = lerp(-0.6f, 1.6f, sweep / 0.35f) * w
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                    start = Offset(sx - w * 0.25f, 0f), end = Offset(sx + w * 0.25f, h),
                ),
            )
        }
    }
}
