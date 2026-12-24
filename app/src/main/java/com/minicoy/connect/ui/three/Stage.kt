package com.minicoy.connect.ui.three

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.AndroidEmbeddedExternalSurface
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import com.minicoy.connect.ui.motion.Beat
import com.minicoy.connect.ui.motion.LocalAmbientStill
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How a 3D view turns. It drifts by itself; a finger spins it with real momentum, tips it a little,
 * and a tap makes it hop.
 */
class Spin(var yaw: Float = 0.4f, private val drift: Float = 0.22f, private val rest: Float = 0.42f) {
    var pitch = rest; private set
    /** Height of the hop, and how squashed it is on landing. */
    var hop = 0f; private set
    private var hopSpeed = 0f
    private var speed = drift
    private var tipSpeed = 0f
    /** Set going by a finger, and not yet back to its own slow drift. */
    private var stirred = false
    private val touched = Channel<Unit>(Channel.CONFLATED)
    internal var held = false
        set(value) { field = value; if (value) touched.trySend(Unit) }

    /** Sleeps for [millis], or until a finger comes. */
    internal suspend fun nap(millis: Long) { withTimeoutOrNull(millis) { touched.receive() } }

    fun drag(dx: Float, dy: Float, width: Float) {
        val turn = dx / width * 4.2f
        yaw += turn
        pitch = (pitch + dy / width * 1.3f).coerceIn(0.08f, 1.15f)
        tipSpeed = 0f
    }

    fun fling(velocityX: Float, width: Float) { speed = (velocityX / width * 4.2f).coerceIn(-14f, 14f); stirred = true }
    fun poke() { stirred = true; hopSpeed = 5.2f; speed += if (speed >= 0) 3.4f else -3.4f; touched.trySend(Unit) }

    /**
     * Moves on by [dt] seconds. When [still], what nobody touched stands still at once, and a push
     * runs out and comes fully to rest, so nothing has to be drawn any more.
     */
    fun step(dt: Float, still: Boolean) {
        if (!held) {
            if (!still) { if (abs(speed) <= drift * 1.6f) stirred = false }
            else if (!stirred || abs(speed) < 0.02f) { speed = 0f; stirred = false }
            val want = if (still) 0f else if (speed < 0) -drift else drift
            speed += (want - speed) * minOf(1f, dt * 1.5f)
            yaw += speed * dt
            tipSpeed += ((rest - pitch) * 42f - tipSpeed * 7f) * dt
            pitch += tipSpeed * dt
            if (abs(rest - pitch) < 0.0005f && abs(tipSpeed) < 0.005f) { pitch = rest; tipSpeed = 0f }
        }
        if (hop != 0f || hopSpeed != 0f) {
            hopSpeed -= 19f * dt; hop += hopSpeed * dt
            if (hop < 0f) { hop = 0f; hopSpeed = if (abs(hopSpeed) > 1.1f) -hopSpeed * 0.42f else 0f }
        }
    }

    internal val busy get() = held || abs(speed) > drift * 1.6f || hop > 0.001f
}

@Composable
fun rememberSpin(yaw: Float = 0.4f, drift: Float = 0.22f, rest: Float = 0.42f): Spin = remember { Spin(yaw, drift, rest) }

/** Turn with a sideways drag; up-and-down drags are left to the list the view sits in. Tap to make it hop. */
fun Modifier.spinnable(spin: Spin, onTap: () -> Unit = {}): Modifier = this.pointerInput(spin) { spinGestures(spin, onTap) }

internal suspend fun PointerInputScope.spinGestures(spin: Spin, onTap: () -> Unit) = awaitEachGesture {
    spinOnce(spin, awaitFirstDown(requireUnconsumed = false), size.width.toFloat(), onTap)
}

/** One touch on a 3D view, from finger down to finger up. */
internal suspend fun AwaitPointerEventScope.spinOnce(spin: Spin, down: PointerInputChange, width: Float, onTap: () -> Unit) {
    val tracker = VelocityTracker()
    val start = awaitTouchSlopOrCancellation(down.id) { change, over ->
        // Only a mostly sideways move is a spin; the rest belongs to the list.
        if (abs(over.x) > abs(over.y) * 0.8f) change.consume()
    }
    if (start == null) {
        val up = currentEvent.changes.firstOrNull { it.id == down.id }
        if (up != null && !up.pressed && !up.isConsumed) { spin.poke(); onTap() }
        return
    }
    spin.held = true
    try {
        drag(start.id) { c ->
            tracker.addPosition(c.uptimeMillis, c.position)
            val d = c.positionChange()
            spin.drag(d.x, d.y, width)
            c.consume()
        }
    } finally {
        spin.held = false
        spin.fling(tracker.calculateVelocity().x, width)
    }
}

/** The raw 3D surface. [frame] is asked for the scene each time it draws, with the running time. */
@Composable
private fun Stage(spin: Spin, modifier: Modifier, frame: (time: Float) -> Frame3D, fallback: @Composable () -> Unit) {
    val still by rememberUpdatedState(LocalAmbientStill.current)
    val scene by rememberUpdatedState(frame)
    var failed by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(420), label = "stage")
    if (failed) { Box(modifier) { fallback() }; return }
    GlStage.standIn?.let { paint ->
        androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
            val picture = remember { paint(scene(2f), constraints.maxWidth, constraints.maxHeight).asImageBitmap() }
            androidx.compose.foundation.Image(picture, null, Modifier.fillMaxSize())
        }
        return
    }
    AndroidEmbeddedExternalSurface(modifier.graphicsLayer { this.alpha = alpha }, isOpaque = false) {
        onSurface { surface, startW, startH ->
            var w = startW; var h = startH
            surface.onChanged { a, b -> w = a; h = b }
            val win = withContext(GlStage.dispatcher) { GlStage.open(surface) }
            if (win == null) { failed = true; return@onSurface }
            try {
                val beat = Beat()
                var last = 0L
                var time = 0f
                var drawn: Frame3D? = null
                var drawnW = 0; var drawnH = 0
                while (true) {
                    // Full rate under a finger. While it only drifts it keeps to the shared beat.
                    if (!spin.busy) beat.rest(spin::nap)
                    val now = withFrameNanos { it }
                    val onBeat = beat.due(now)
                    val drifts = !spin.busy
                    if (drifts && !onBeat) continue
                    val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    last = now
                    if (!still) time += dt
                    spin.step(dt, still)
                    val f = scene(time)
                    // Standing still, the picture on screen is already right.
                    if (f == drawn && w == drawnW && h == drawnH) { if (still) spin.nap(250); continue }
                    val toW = w; val toH = h
                    val done = if (drifts) {
                        // A 3D picture is on screen one redraw after it's handed over. Drawn now and held
                        // back until just before the next beat, it doesn't need a redraw of its own.
                        withContext(GlStage.dispatcher) { win.paint(f, toW, toH) } && run {
                            beat.restBeforeShowing(now, spin::nap)
                            withContext(GlStage.dispatcher) { win.show() }
                        }
                    } else withContext(GlStage.dispatcher) { win.paint(f, toW, toH) && win.show() }
                    if (done) { shown = true; drawn = f; drawnW = toW; drawnH = toH }
                }
            } finally {
                withContext(NonCancellable + GlStage.dispatcher) { win.close() }
            }
        }
    }
}

/**
 * Minicoy in 3D, standing in clear air so any sky or water can lie behind it, with calm shallows
 * around its beach. [day] 1 is noon, 0 is night with the lamp turning.
 */
@Composable
fun IslandStage(spin: Spin, day: Float, modifier: Modifier = Modifier, boatColor: Int = 0xEE6A4D, distance: Float = 88f, lookY: Float = 4f, clouds: Boolean = true) {
    val light by rememberUpdatedState(day)
    val boat = "boat:" + (boatColor and 0xFFFFFF).toString(16)
    Stage(spin, modifier, { t ->
        val lift = spin.hop * 1.6f
        val a = t * 0.16f + 2.2f
        Frame3D(
            nodes = listOfNotNull(
                Node("island", y = 0f),
                Node(boat, 20.5f * cos(a), 0.05f * sin(t * 2f), 20.5f * sin(a), turn = -a - 1.57f, scale = 0.82f, tilt = 3f * sin(t * 1.3f)),
                if (!clouds) null else Node("cloud", -13f + ((t * 0.55f) % 34f) - 4f, 14.5f, -8f, scale = 1.05f),
                if (!clouds) null else Node("cloud", 15f - ((t * 0.38f) % 36f), 17f, 7f, turn = 0.7f, scale = 0.8f),
            ),
            yaw = spin.yaw, pitch = spin.pitch, distance = distance, lookY = lookY - lift, lens = 30f,
            day = light, time = t, island = true, beam = true,
        )
    }) {}
}

/** One small 3D object that turns under a finger. [fallback] shows on the rare phone without 3D. */
@Composable
fun ThingStage(thing: Thing, tint: Int, modifier: Modifier = Modifier, spin: Spin = rememberSpin(yaw = -0.5f, drift = 0.55f, rest = 0.30f), interactive: Boolean = true, fallback: @Composable () -> Unit = {}) {
    val haptics = LocalHapticFeedback.current
    val dark = com.minicoy.connect.ui.theme.LocalDarkTheme.current
    val key = thing.name + ":" + (tint and 0xFFFFFF).toString(16)
    val hands = if (interactive) Modifier.spinnable(spin) { haptics.performHapticFeedback(HapticFeedbackType.ContextClick) } else Modifier
    Box(modifier.then(hands)) {
        Stage(spin, Modifier.fillMaxSize(), { t ->
            Frame3D(listOf(Node(key, tilt = 0f)), spin.yaw, spin.pitch, 26f, -spin.hop * 1.2f - 0.22f * sin(t * 1.8f), 25f, if (dark) 0.86f else 1f, t, island = false, beam = false, sway = 0.8f)
        }, fallback)
    }
}

/** Gives the houses their roof colours, in order along the island, and starts building it. Call before the first 3D view. */
@OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
fun setIslandRoofs(colors: List<androidx.compose.ui.graphics.Color>) {
    GlStage.roofs = colors.map { it.toArgb() and 0xFFFFFF }.toIntArray()
    kotlinx.coroutines.GlobalScope.launch(GlStage.dispatcher) { GlStage.warmUp() }
}

/** Whether the island can appear without a pause. */
fun islandReady() = GlStage.warm

private val pictures = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(40)

/**
 * A 3D object as a still picture, for places with many of them (tiles, menus). Drawn once, then
 * shared; it bobs a little so it still feels afloat. [fallback] shows until it's ready.
 */
@Composable
fun ThingPicture(thing: Thing, tint: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, bob: Boolean = true, fallback: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}) {
    val color = tint.toArgb() and 0xFFFFFF
    val side = with(androidx.compose.ui.platform.LocalDensity.current) { 84.dp.roundToPx() }
    val key = "${thing.name}:${color.toString(16)}:$side"
    var image by remember(key) { mutableStateOf(pictures.get(key)) }
    androidx.compose.runtime.LaunchedEffect(key) {
        if (image == null) image = withContext(GlStage.dispatcher) {
            runCatching { GlStage.picture(Frame3D(listOf(Node(thing.name + ":" + color.toString(16))), -0.55f, 0.34f, 26f, 0f, 24f, 1f, 1.2f, island = false, beam = false), side) }.getOrNull()
        }?.asImageBitmap()?.also { pictures.put(key, it) }
    }
    val time = com.minicoy.connect.ui.motion.rememberIdleTime()
    val phase = remember { (thing.ordinal * 1.7f) % 6f }
    Box(modifier) {
        val picture = image
        if (picture == null) fallback()
        else androidx.compose.foundation.Image(picture, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer {
            if (bob) { translationY = sin(time.value * 1.5f + phase) * size.height * 0.025f; rotationZ = sin(time.value * 1.1f + phase) * 2.2f }
        })
    }
}
