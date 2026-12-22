package com.minicoy.connect.ui.motion

import android.os.SystemClock
import androidx.lifecycle.compose.currentStateAsState
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.delay

/** Shared timing curves, taken from the two design files. */
object Motion {
    /** Navigation tab menu: `--ease-smooth`. Fast start, long soft landing. */
    val EaseSmooth = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    /** Weather card: text and card entrances. */
    val EaseRise = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
    /** Weather card: segmented indicator slide. */
    val EaseSwap = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
    /** Count-up numbers (ease-out quart). */
    val EaseOutQuart = CubicBezierEasing(0.25f, 1f, 0.5f, 1f)
}

/** True when the phone's "Remove animations" setting is on: ambient motion then stays still. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * Seconds since this composable appeared, ticking every frame for full scenes (sky, waves, splash).
 * Frozen at 0 when motion is reduced, and paused while the app is in the background so a scene
 * never burns battery off screen. It carries on from where it paused.
 */
@Composable
fun rememberSceneTime(): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    val reduce = rememberReduceMotion()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val resumed = state.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    if (!reduce && resumed) LaunchedEffect(Unit) {
        val base = t.floatValue
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { t.floatValue = base + (it - start) / 1_000_000_000f }
    }
    return t
}

/** Weather-card "rise": fade up 10dp and un-blur (the blur needs Android 12+). */
fun Modifier.riseIn(delayMillis: Int = 0, enabled: Boolean = true, distance: Float = 10f): Modifier = composed {
    val p = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (enabled && p.value < 1f) {
            delay(delayMillis.toLong())
            p.animateTo(1f, tween(600, easing = Motion.EaseRise))
        }
    }
    graphicsLayer {
        val v = p.value
        alpha = v
        translationY = (1f - v) * distance.dp.toPx()
        val r = (1f - v) * 6.dp.toPx()
        renderEffect = if (android.os.Build.VERSION.SDK_INT >= 31 && r > 0.5f) BlurEffect(r, r) else null
    }
}

/** Weather-card "card-in": rises 30dp and grows from 97% while fading in. */
fun Modifier.cardIn(delayMillis: Int = 0): Modifier = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMillis.toLong())
        p.animateTo(1f, tween(1000, easing = Motion.EaseRise))
    }
    graphicsLayer {
        val v = p.value
        alpha = v
        translationY = (1f - v) * 30.dp.toPx()
        val s = 0.97f + 0.03f * v
        scaleX = s; scaleY = s
    }
}

/**
 * Remembers which list rows have already made their entrance, so a row rises in once
 * (staggered with the others that appear at the same moment) and not on every scroll back.
 */
class RevealTracker {
    private val seen = HashSet<Any>()
    private var batchStart = 0L
    private var inBatch = 0

    /** Delay for a newly seen key, or null if it was already revealed. */
    fun claim(key: Any): Int? {
        if (!seen.add(key)) return null
        val now = SystemClock.uptimeMillis()
        if (now - batchStart > 140) { batchStart = now; inBatch = 0 }
        return (inBatch++).coerceAtMost(7) * 60
    }
}

@Composable
fun rememberRevealTracker() = remember { RevealTracker() }

/** Rows swing up into the list the first time they appear, one after another. */
fun Modifier.revealOnce(tracker: RevealTracker, key: Any): Modifier = composed {
    val delayMs = remember(key) { tracker.claim(key) }
    val p = remember(key) { Animatable(if (delayMs == null) 1f else 0f) }
    val still = rememberReduceMotion()
    LaunchedEffect(key) {
        if (p.value >= 1f) return@LaunchedEffect
        if (still) { p.snapTo(1f); return@LaunchedEffect }
        delay(delayMs?.toLong() ?: 0L)
        p.animateTo(1f, spring(dampingRatio = 0.66f, stiffness = 190f))
    }
    graphicsLayer {
        val q = p.value
        if (q != 1f) {
            transformOrigin = TransformOrigin(0.5f, 1f); cameraDistance = 18f
            rotationX = (1f - q) * -26f; translationY = (1f - q) * 70.dp.toPx(); alpha = (q * 1.5f).coerceIn(0f, 1f)
        }
    }
}

/**
 * Press feedback for cards and tiles: they give under the finger and lean towards it in 3D, then
 * spring back level. Doesn't take the tap.
 */
fun Modifier.pressScale(pressed: Float = 0.97f): Modifier = composed {
    var down by remember { mutableStateOf(false) }
    val lean = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val still = rememberReduceMotion()
    val s by animateFloatAsState(
        if (down) pressed else 1f,
        if (down) tween(110) else spring(dampingRatio = 0.42f, stiffness = 460f),
        label = "press",
    )
    pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            down = true
            if (!still) {
                val to = Offset((d.position.x / size.width - 0.5f) * 2f, (d.position.y / size.height - 0.5f) * 2f)
                scope.launch { lean.animateTo(to, tween(130, easing = Motion.EaseSmooth)) }
            }
            waitForUpOrCancellation(pass = PointerEventPass.Final)
            down = false
            scope.launch { lean.animateTo(Offset.Zero, spring(dampingRatio = 0.34f, stiffness = 280f)) }
        }
    }.graphicsLayer {
        scaleX = s; scaleY = s
        val l = lean.value
        if (l != Offset.Zero) { cameraDistance = 14f; rotationY = l.x * 6.5f; rotationX = -l.y * 6.5f }
    }
}

/**
 * Title whose letters drop in and bounce to rest. Tap it and a wave runs through the word.
 * Breaks between words when the line is full.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun KineticText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, startDelay: Int = 0) {
    val still = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    val letters = remember(text) { List(text.length) { Animatable(if (still) 0f else 1f) } }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(text) {
        if (!still) letters.forEachIndexed { i, a -> launch { delay(startDelay + i * 32L); a.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 230f)) } }
    }
    androidx.compose.foundation.layout.FlowRow(
        modifier.clearAndSetSemantics { contentDescription = text; heading() }.pointerInput(text) {
            detectTapGestures {
                if (still) return@detectTapGestures
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ContextClick)
                letters.forEachIndexed { i, a -> scope.launch { delay(i * 26L); a.animateTo(0f, spring(dampingRatio = 0.30f, stiffness = 320f), initialVelocity = 9f) } }
            }
        },
    ) {
        var at = 0
        text.split(' ').forEach { word ->
            val from = at
            Row {
                word.forEachIndexed { k, c ->
                    Text(c.toString(), style = style, color = color, modifier = Modifier.graphicsLayer {
                        val v = letters[from + k].value
                        translationY = -v * 34.dp.toPx(); rotationZ = v * (if (k % 2 == 0) -16f else 14f); alpha = (1.4f - v * 1.4f).coerceIn(0f, 1f)
                    })
                }
                if (from + word.length < text.length) Text(" ", style = style)
            }
            at += word.length + 1
        }
    }
}

/** Text that rises in on first show and whenever its value changes (weather card `swapText`). */
@Composable
fun RiseText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    delayMillis: Int = 0,
    maxLines: Int = 1,
) {
    AnimatedContent(
        targetState = text,
        modifier = modifier.riseIn(delayMillis),
        transitionSpec = {
            (fadeIn(tween(600, delayMillis, Motion.EaseRise)) +
                slideInVertically(tween(600, delayMillis, Motion.EaseRise)) { (it * 0.4f).toInt() }) togetherWith
                fadeOut(tween(150)) using SizeTransform(clip = false)
        },
        label = "rise",
    ) { Text(it, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis) }
}

/** A light sweep across placeholder shapes while content loads. */
fun Modifier.shimmer(): Modifier = composed {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "x")
    val shine = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 0.07f else 0.6f
    drawWithContent {
        drawContent()
        val w = size.width
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = shine), Color.Transparent),
                start = Offset(w * x - w * 0.4f, 0f),
                end = Offset(w * x, size.height),
            ),
        )
    }
}

@Composable
private fun Bone(widthFraction: Float, height: Int, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(widthFraction).height(height.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
}

/** Card-shaped placeholders shown instead of a spinner on first load. */
@Composable
fun SkeletonCards(count: Int = 3, modifier: Modifier = Modifier, withAvatar: Boolean = true) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(count) { i ->
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                    .riseIn(i * 80)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .shimmer()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (withAvatar) Row {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Bone(0.45f, 14)
                        Bone(0.3f, 12)
                    }
                }
                Bone(1f, 14)
                Bone(0.7f, 14)
            }
        }
    }
}
