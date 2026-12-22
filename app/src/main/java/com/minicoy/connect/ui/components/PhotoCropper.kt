package com.minicoy.connect.ui.components

import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.background
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.minicoy.connect.data.ImageCompressor
import com.minicoy.connect.ui.motion.TapFx
import com.minicoy.connect.ui.motion.ToyKind
import com.minicoy.connect.ui.motion.drawToy
import com.minicoy.connect.ui.sea.islandPage
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What a photo is being cut for. */
enum class CropFor(internal val aspect: Float, internal val round: Boolean, internal val outWidth: Int, internal val file: String, internal val title: String) {
    Avatar(1f, true, 1024, "avatar", "Your photo"),
    /** The same 3:1 shape the profile shows. */
    Cover(3f, false, 1600, "cover", "Your cover"),
}

private const val MAX_ZOOM = 5f

/**
 * Where the photo lies under the window. The window stays still; the photo moves. Its centre is
 * [offset] away from the window's centre, and [zoom] 1 is the size that only just fills the window,
 * so there can never be an empty edge once it has settled.
 */
private class CropState(val photo: Bitmap, private val aspect: Float) {
    val image: ImageBitmap = photo.asImageBitmap()
    var zoom by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    var turns by mutableIntStateOf(0)
    var window by mutableStateOf(Size.Zero)
    /** Turning, in degrees, on its way to [heading], and the size it fills the window at; both glide after a turn. */
    val angle = Animatable(0f)
    var heading by mutableFloatStateOf(0f)
    val fit = Animatable(0f)

    private val sideways get() = turns % 2 != 0
    private val wide get() = (if (sideways) photo.height else photo.width).toFloat()
    private val tall get() = (if (sideways) photo.width else photo.height).toFloat()
    fun fitNow() = if (window == Size.Zero) 1f else max(window.width / wide, window.height / tall)

    fun limit(z: Float = zoom): Offset {
        val s = fitNow() * z
        return Offset(((wide * s - window.width) / 2f).coerceAtLeast(0f), ((tall * s - window.height) / 2f).coerceAtLeast(0f))
    }

    fun inside(o: Offset, z: Float = zoom): Offset { val l = limit(z); return Offset(o.x.coerceIn(-l.x, l.x), o.y.coerceIn(-l.y, l.y)) }

    /** Moves with the fingers; past an edge the photo pulls back like elastic. */
    fun pull(by: Offset) {
        val l = limit()
        fun axis(v: Float, d: Float, m: Float): Float { val over = (abs(v) - m).coerceAtLeast(0f); return if (over > 0f && v * d > 0f) v + d * (1f / (1f + over / 60f)) * 0.5f else v + d }
        offset = Offset(axis(offset.x, by.x, l.x), axis(offset.y, by.y, l.y))
    }

    /** Zooms about a point given from the window's centre, so what is under the fingers stays there. */
    fun zoomAt(point: Offset, by: Float) {
        val to = (zoom * by).coerceIn(0.7f, MAX_ZOOM * 1.25f)
        val k = to / zoom
        offset = point - (point - offset) * k
        zoom = to
    }
}

/**
 * Lets someone choose which part of a photo to use. Drag to move, pinch or use the slider to zoom,
 * double-tap to jump in or out, and turn it a quarter at a time. The result is a new image file in
 * the app's cache; the original is never touched.
 */
@Composable
fun PhotoCropper(source: Uri, purpose: CropFor, onDone: (Uri) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var state by remember(source) { mutableStateOf<CropState?>(null) }
    var problem by remember(source) { mutableStateOf<String?>(null) }
    var cutting by remember { mutableStateOf(false) }
    var touching by remember { mutableStateOf(false) }
    var motion by remember { mutableStateOf<Job?>(null) }

    BackHandler(onBack = onCancel)
    LaunchedEffect(source) {
        try { state = CropState(ImageCompressor.load(context, source, 2048), purpose.aspect) }
        catch (e: CancellationException) { throw e }
        catch (_: Throwable) { problem = "This photo can't be opened. Try another one." }
    }

    /** Lets the photo come to rest inside the window, keeping the speed it was thrown with. */
    fun settle(s: CropState, throwBy: Offset = Offset.Zero) {
        motion?.cancel()
        motion = scope.launch {
            val z = s.zoom.coerceIn(1f, MAX_ZOOM)
            val to = s.inside(s.offset * (z / s.zoom) + throwBy * 0.16f, z)
            launch { Animatable(s.zoom).animateTo(z, spring(dampingRatio = 0.72f, stiffness = 260f)) { s.zoom = value } }
            Animatable(s.offset, Offset.VectorConverter).animateTo(to, spring(dampingRatio = 0.78f, stiffness = 190f), initialVelocity = throwBy) { s.offset = value }
        }
    }
    fun glide(s: CropState, zoom: Float, about: Offset = Offset.Zero) {
        motion?.cancel()
        motion = scope.launch {
            val from = s.zoom; val start = s.offset
            val end = s.inside(about - (about - start) * (zoom / from), zoom)
            Animatable(0f).animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 210f)) { s.zoom = from + (zoom - from) * value; s.offset = start + (end - start) * value }
        }
    }

    Column(Modifier.fillMaxSize().islandPage().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TopBarButton(Icons.Rounded.Close, "Cancel", onCancel)
            Text(purpose.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 10.dp))
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp).clip(RoundedCornerShape(34.dp)), contentAlignment = Alignment.Center) {
            val s = state
            val grid by animateFloatAsState(if (touching) 1f else 0f, tween(if (touching) 120 else 420), label = "grid")
            val veil = Color(0xFF04111B)
            when {
                problem != null -> Column(Modifier.padding(24.dp)) { ErrorBanner(problem) }
                s == null -> SurfDots(color = MaterialTheme.colorScheme.primary)
                else -> {
                    val pad = with(androidx.compose.ui.platform.LocalDensity.current) { 18.dp.toPx() }
                    val w = minOf(constraints.maxWidth - pad * 2f, (constraints.maxHeight - pad * 2f) * purpose.aspect)
                    val win = Size(w, w / purpose.aspect)
                    LaunchedEffect(s, win) { s.window = win; s.fit.snapTo(s.fitNow()); s.offset = s.inside(s.offset) }
                    Canvas(
                        Modifier.fillMaxSize()
                            .semantics { contentDescription = "Photo. Drag to move, pinch to zoom."; stateDescription = "Zoom ${(s.zoom * 100).toInt()} percent" }
                            .pointerInput(s) {
                                var lastTap = 0L; var lastSpot = Offset.Zero
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    motion?.cancel(); touching = true
                                    val middle = Offset(this.size.width / 2f, this.size.height / 2f)
                                    val speed = VelocityTracker()
                                    var moved = 0f; var pinched = false
                                    do {
                                        val e = awaitPointerEvent()
                                        val pan = e.calculatePan(); val zoom = e.calculateZoom()
                                        if (e.changes.count { it.pressed } > 1) pinched = true
                                        moved += pan.getDistance()
                                        if (zoom != 1f) s.zoomAt(e.calculateCentroid(useCurrent = false) - middle, zoom)
                                        if (pan != Offset.Zero) s.pull(pan)
                                        e.changes.firstOrNull { it.id == down.id }?.let { speed.addPosition(it.uptimeMillis, it.position) }
                                        e.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } while (e.changes.any { it.pressed })
                                    touching = false
                                    val at = down.position - middle
                                    if (moved < viewConfiguration.touchSlop && !pinched) {
                                        val again = down.uptimeMillis - lastTap < viewConfiguration.doubleTapTimeoutMillis && (at - lastSpot).getDistance() < 90f
                                        lastTap = if (again) 0L else down.uptimeMillis; lastSpot = at
                                        if (again) { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); if (s.zoom > 1.6f) glide(s, 1f) else glide(s, 2.6f, at) } else settle(s)
                                    } else {
                                        val v = speed.calculateVelocity()
                                        settle(s, if (pinched) Offset.Zero else Offset(v.x, v.y))
                                    }
                                }
                            },
                    ) {
                        drawRect(veil)
                        val c = center
                        val box = Rect(Offset(c.x - win.width / 2f, c.y - win.height / 2f), win)
                        if (s.fit.value <= 0f) return@Canvas
                        val fit = s.fit.value
                        // While it swings round, the photo turns about the window's centre, not its own.
                        val lag = Math.toRadians((s.angle.value - s.heading).toDouble())
                        val cs = kotlin.math.cos(lag).toFloat(); val sn = kotlin.math.sin(lag).toFloat()
                        withTransform({
                            translate(c.x + s.offset.x * cs - s.offset.y * sn, c.y + s.offset.x * sn + s.offset.y * cs)
                            rotate(s.angle.value, Offset.Zero)
                            scale(fit * s.zoom, fit * s.zoom, Offset.Zero)
                        }) { drawImage(s.image, dstOffset = IntOffset(-s.photo.width / 2, -s.photo.height / 2), filterQuality = FilterQuality.Medium) }
                        // Everything outside the window is veiled, a little less while a finger moves the photo.
                        val hole = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(Offset.Zero, this@Canvas.size))
                            if (purpose.round) addOval(box) else addRoundRect(RoundRect(box, CornerRadius(26.dp.toPx())))
                        }
                        drawPath(hole, veil, alpha = 0.78f - 0.26f * grid)
                        val rim = Path().apply { if (purpose.round) addOval(box) else addRoundRect(RoundRect(box, CornerRadius(26.dp.toPx()))) }
                        if (grid > 0.01f) clipPath(rim) {
                            for (i in 1..2) {
                                drawLine(Color.White, Offset(box.left + box.width * i / 3f, box.top), Offset(box.left + box.width * i / 3f, box.bottom), 1.dp.toPx(), alpha = 0.55f * grid)
                                drawLine(Color.White, Offset(box.left, box.top + box.height * i / 3f), Offset(box.right, box.top + box.height * i / 3f), 1.dp.toPx(), alpha = 0.55f * grid)
                            }
                        }
                        drawPath(rim, Color.White, style = Stroke((2.5f + 1.5f * grid).dp.toPx()))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Drag to move, pinch to zoom", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        val s = state
        // Zoom and turn on their own raft, clear of the waves.
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().islandCard(RoundedCornerShape(24.dp), 10.dp).background(MaterialTheme.colorScheme.surface).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IconButton(onClick = { s?.let { glide(it, 1f, Offset.Zero) } }, enabled = s != null && s.zoom > 1.02f, fx = TapFx.Bubbles) { Icon(Icons.Rounded.RestartAlt, "Reset zoom") }
            ZoomLine(s?.zoom ?: 1f, enabled = s != null, Modifier.weight(1f)) { v -> s?.let { motion?.cancel(); it.zoomAt(Offset.Zero, v / it.zoom); it.offset = it.inside(it.offset) } }
            IconButton(
                onClick = {
                    s?.let {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        it.turns = (it.turns + 1) % 4
                        it.heading += 90f
                        // What was at the window's centre stays there while the photo swings round.
                        it.offset = Offset(-it.offset.y, it.offset.x)
                        settle(it)
                        scope.launch { it.fit.animateTo(it.fitNow(), spring(dampingRatio = 0.7f, stiffness = 190f)) }
                        scope.launch { it.angle.animateTo(it.heading, spring(dampingRatio = 0.62f, stiffness = 190f)) }
                    }
                },
                enabled = s != null, fx = TapFx.Whirl,
            ) { Icon(Icons.AutoMirrored.Rounded.RotateRight, "Turn a quarter") }
        }
        PrimaryButton(
            "Use this photo",
            {
                val c = state ?: return@PrimaryButton
                motion?.cancel(); cutting = true
                scope.launch {
                    try {
                        val z = c.zoom.coerceIn(1f, MAX_ZOOM); val o = c.inside(c.offset * (z / c.zoom), z)
                        onDone(ImageCompressor.crop(context, c.photo, c.window.width, c.window.height, o.x, o.y, c.fitNow() * z, c.turns, purpose.outWidth, purpose.file))
                    } catch (e: CancellationException) { throw e }
                    catch (_: Throwable) { problem = "Couldn't cut this photo. Try another one."; state = null }
                    finally { cutting = false }
                }
            },
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            enabled = s != null, loading = cutting,
        )
    }
}

/** Zoom as a rope on the water with a lifebuoy that rolls along it. */
@Composable
private fun ZoomLine(zoom: Float, enabled: Boolean, modifier: Modifier, onZoom: (Float) -> Unit) {
    val color = MaterialTheme.colorScheme.primary; val rest = MaterialTheme.colorScheme.surfaceContainerHighest
    val change by rememberUpdatedState(onZoom)
    val at = zoom.coerceIn(1f, MAX_ZOOM)
    Canvas(
        modifier.height(48.dp).semantics {
            contentDescription = "Zoom"
            progressBarRangeInfo = ProgressBarRangeInfo(at, 1f..MAX_ZOOM)
            setProgress { v -> change(v.coerceIn(1f, MAX_ZOOM)); true }
        }.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            val pad = 18.dp.toPx()
            fun pick(x: Float) = change(1f + ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * (MAX_ZOOM - 1f))
            awaitEachGesture {
                val down = awaitFirstDown(); pick(down.position.x); down.consume()
                drag(down.id) { pick(it.position.x); it.consume() }
            }
        },
    ) {
        val pad = 18.dp.toPx()
        val f = (at - 1f) / (MAX_ZOOM - 1f)
        val x = pad + (size.width - 2 * pad) * f
        val line = 7.dp.toPx()
        drawLine(rest, Offset(pad, center.y), Offset(size.width - pad, center.y), line, StrokeCap.Round)
        if (f > 0f) drawLine(color, Offset(pad, center.y), Offset(x, center.y), line, StrokeCap.Round)
        drawCircle(Color.Black.copy(alpha = 0.16f), 14.dp.toPx(), Offset(x, center.y + 2.dp.toPx()))
        // It turns as far as it would if it really rolled.
        drawToy(ToyKind.Buoy, Offset(x, center.y), 14.dp.toPx(), (x - pad) / 14.dp.toPx())
    }
}
