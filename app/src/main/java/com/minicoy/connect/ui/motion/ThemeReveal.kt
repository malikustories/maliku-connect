package com.minicoy.connect.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max

/**
 * Lets any control switch the theme with a circular reveal that grows from a point on screen.
 * Get it with [LocalThemeSwitcher]; pass the control's centre in root coordinates.
 */
fun interface ThemeSwitcher {
    fun switchTo(dark: Boolean, origin: Offset)
}

val LocalThemeSwitcher = staticCompositionLocalOf<ThemeSwitcher?> { null }

private val RevealEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/**
 * Wraps the whole UI. On a switch it photographs what is on screen, applies the new theme at once
 * underneath, then wipes the photo away inside a circle that grows from the origin until it has
 * passed the farthest corner of the window (status and navigation bars included).
 *
 * Rapid taps: a new switch during a reveal photographs the screen exactly as it looks mid-reveal
 * (new theme inside the circle, old outside) and starts a fresh circle from there, so nothing jumps.
 * With "Remove animations" on, the theme simply changes.
 *
 * @param applyTheme stores the choice (AppearanceStore), which recomposes [content] in the new theme.
 */
@Composable
fun ThemeRevealHost(
    applyTheme: (dark: Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val reduce = rememberReduceMotion()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val apply by rememberUpdatedState(applyTheme)

    var snapshot by remember { mutableStateOf<ImageBitmap?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val radius = remember { Animatable(0f) }
    var job by remember { mutableStateOf<Job?>(null) }

    val switcher = remember {
        ThemeSwitcher { dark, from ->
            job?.cancel()
            job = scope.launch {
                val sizePx = layer.size
                if (reduce || sizePx == IntSize.Zero) {
                    snapshot = null
                    apply(dark)
                    return@launch
                }
                // What's on screen now: the UI, plus any reveal still in flight on top of it.
                val live = layer.toImageBitmap()
                val previous = snapshot
                val frame = if (previous == null) live else composite(live, previous, origin, radius.value, density, direction)

                origin = from
                radius.snapTo(0f)
                snapshot = frame
                apply(dark)
                // Let the new theme lay out and draw once under the photo before the circle opens.
                withFrameNanos { }
                withFrameNanos { }
                val w = sizePx.width.toFloat()
                val h = sizePx.height.toFloat()
                val farthest = hypot(max(from.x, w - from.x), max(from.y, h - from.y))
                // If a newer switch cancels this, it has already captured the frame and takes over.
                radius.animateTo(farthest, tween(durationFor(farthest, density.density), easing = RevealEase))
                snapshot = null
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        ) {
            CompositionLocalProvider(LocalThemeSwitcher provides switcher, content = content)
        }
        val shot = snapshot
        if (shot != null) {
            // Only a picture: touches pass through to the live UI underneath, which sits in exactly the
            // same place, so the toggle can be tapped again mid-reveal.
            Canvas(Modifier.fillMaxSize()) { drawOutsideCircle(shot, origin, radius.value) }
        }
    }
}

/** Longer screens take a little longer, so the wipe moves at a similar speed everywhere. */
private fun durationFor(radiusPx: Float, density: Float): Int {
    val dp = radiusPx / density
    return (420 + dp * 0.45f).toInt().coerceIn(480, 820)
}

private fun DrawScope.drawOutsideCircle(image: ImageBitmap, center: Offset, r: Float) {
    if (r <= 0.5f) {
        drawImage(image)
        return
    }
    val hole = Path().apply { addOval(Rect(center, r)) }
    clipPath(hole, ClipOp.Difference) { drawImage(image) }
}

/** The screen as currently shown: [under] with [over] still covering everything outside the circle. */
private fun composite(
    under: ImageBitmap,
    over: ImageBitmap,
    center: Offset,
    r: Float,
    density: androidx.compose.ui.unit.Density,
    direction: androidx.compose.ui.unit.LayoutDirection,
): ImageBitmap {
    val out = ImageBitmap(under.width, under.height)
    CanvasDrawScope().draw(density, direction, androidx.compose.ui.graphics.Canvas(out), Size(under.width.toFloat(), under.height.toFloat())) {
        drawImage(under.software())
        drawOutsideCircle(over.software(), center, r)
    }
    return out
}

/** Screenshots can be hardware bitmaps, which a software canvas can't draw: copy those once. */
private fun ImageBitmap.software(): ImageBitmap {
    val bitmap = asAndroidBitmap()
    return if (android.os.Build.VERSION.SDK_INT >= 26 && bitmap.config == android.graphics.Bitmap.Config.HARDWARE)
        bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, false).asImageBitmap()
    else this
}
