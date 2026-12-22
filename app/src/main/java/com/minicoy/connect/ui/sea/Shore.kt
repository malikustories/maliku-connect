package com.minicoy.connect.ui.sea

import android.graphics.Bitmap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.minicoy.connect.ui.motion.rememberReduceMotion
import com.minicoy.connect.ui.theme.LocalDarkTheme
import com.minicoy.connect.ui.theme.SunGold
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Side of one pixel-art square of sea. */
internal val SeaPixel = 3.dp

/** Lagoon water by day; after dark the plankton that lights Lakshadweep's beaches. Out at sea there is no [wet] sand. */
internal fun shorePalette(dark: Boolean, sand: Color, wet: Boolean = true): ShorePalette = if (dark) ShorePalette(
    wetSand = if (wet) lerp(sand, Color(0xFF1C4A66), 0.42f).toArgb() else 0,
    foam = rgb(0x9CFBFF), foamShade = rgb(0x35CFE8), shallow = rgb(0x0F6A86), lagoon = rgb(0x0B4D69), mid = rgb(0x08354F), deep = rgb(0x06263B),
    crest = rgb(0x1B7C99), spark = rgb(0x7DF7FF), night = true,
) else ShorePalette(
    wetSand = if (wet) lerp(sand, Color(0xFFC79A55), 0.30f).toArgb() else 0,
    foam = rgb(0xFFFFFF), foamShade = rgb(0xD9F6F1), shallow = rgb(0xA6EBE0), lagoon = rgb(0x67D8D1), mid = rgb(0x3CC0C9), deep = rgb(0x25A7BC),
    crest = rgb(0xC4F5EF), spark = rgb(0xFFFFFF), night = false,
)

/** Turns engine frames into images off the main thread, three deep so a frame on screen is never overwritten. */
internal class SeaPainter(private val cols: Int, private val rows: Int) {
    private val buffer = PixelBuffer(cols, rows)
    private val bitmaps = Array(3) { Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888) }
    private val images = Array(3) { bitmaps[it].asImageBitmap() }
    private var next = 0

    fun paint(engine: ShoreEngine, palette: ShorePalette): ImageBitmap {
        engine.render(buffer, palette)
        next = (next + 1) % 3
        bitmaps[next].setPixels(buffer.px, 0, cols, 0, 0, cols, rows)
        return images[next]
    }
}

/**
 * The beach under the whole app. One sea is worked out once and every page shows the same waves in
 * the same place, so moving between screens never breaks the shoreline.
 */
class Shore internal constructor() {
    internal var engine: ShoreEngine? = null
    internal var pixel = 1f
    internal var windowHeight = 0f
    internal var image by mutableStateOf<ImageBitmap?>(null)
    private var goal = 24f

    /** A finger or a landing object at a point in the window. */
    fun touch(x: Float, y: Float, power: Float = 0.8f) {
        val e = engine ?: return
        synchronized(e) { e.poke(x / pixel, (windowHeight - y) / pixel, power) }
    }

    /** Scrolling drags the tide with it: up the sand as you read on, back out as you return. */
    fun scrolled(dy: Float) {
        val e = engine ?: return
        synchronized(e) { e.surge((-dy / pixel * 0.55f).coerceIn(-26f, 26f)) }
    }

    /** One strong wave, e.g. when a list refreshes. */
    fun wave(rowsPerSecond: Float = 70f) {
        val e = engine ?: return
        synchronized(e) { e.surge(rowsPerSecond) }
    }

    /** How high the sea stands, in dp from the bottom of the window. */
    fun tideAt(dp: Float) {
        goal = dp / SeaPixel.value
        engine?.let { synchronized(it) { it.levelGoal = goal } }
    }

    internal fun attach(e: ShoreEngine) { e.level = goal; e.levelGoal = goal; engine = e }

    /** Lets lists move the tide without taking any of their scrolling. */
    val scrollLink = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed.y != 0f) scrolled(consumed.y)
            return Offset.Zero
        }
    }
}

val LocalShore = staticCompositionLocalOf<Shore?> { null }

/** Put once around the app, inside the theme. */
@Composable
fun ProvideShore(content: @Composable () -> Unit) {
    val shore = remember { Shore() }
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val pixel = with(density) { SeaPixel.toPx() }.roundToInt().coerceAtLeast(1)
    val cols = ceil(window.width / pixel.toFloat()).toInt().coerceIn(1, 420)
    val rows = 88
    val dark = LocalDarkTheme.current
    val sand = MaterialTheme.colorScheme.background
    val palette = remember(dark, sand) { shorePalette(dark, sand) }
    val reduce = rememberReduceMotion()
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val awake = state.isAtLeast(Lifecycle.State.RESUMED)
    SideEffect { shore.pixel = pixel.toFloat(); shore.windowHeight = window.height.toFloat() }

    val engine = remember(cols) { ShoreEngine(cols, rows).also { it.swell = 9f; shore.attach(it); repeat(40) { _ -> it.step(0.05f) } } }
    val painter = remember(cols) { SeaPainter(cols, rows) }
    LaunchedEffect(engine, palette, awake, reduce) {
        suspend fun frame(dt: Float) { shore.image = withContext(Dispatchers.Default) { synchronized(engine) { engine.step(dt); painter.paint(engine, palette) } } }
        frame(0f)
        if (reduce || !awake) return@LaunchedEffect
        // Pixel art reads best at a gentle frame rate, and it keeps the battery happy.
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val gone = now - last
            if (gone >= 46_000_000L) { last = now; frame(gone / 1_000_000_000f) }
        }
    }
    CompositionLocalProvider(LocalShore provides shore, content = content)
}

/** Lets every touch on the screen reach the sea, without taking it from whatever is touched. */
fun Modifier.touchesShore(): Modifier = composed {
    val shore = LocalShore.current ?: return@composed this
    pointerInput(shore) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            shore.touch(down.position.x, down.position.y, 0.9f)
        }
    }
}

/**
 * Page background for every screen: sand warmed by the sky, with the pixel sea washing in at the
 * bottom of the window. It covers whatever is behind it, so screens can slide over each other.
 */
fun Modifier.islandPage(): Modifier = composed {
    val shore = LocalShore.current
    val page = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary
    val dark = LocalDarkTheme.current
    val village = com.minicoy.connect.ui.theme.LocalVillageTheme.current
    val top = remember { mutableFloatStateOf(0f) }
    onGloballyPositioned { top.floatValue = it.positionInWindow().y }.drawBehind {
        drawRect(page)
        // Morning light from the top corner; at night, a trace of moonlit lagoon.
        val glow = if (dark) lerp(accent, Color(0xFF2B5EA8), 0.72f).copy(alpha = 0.20f) else (village?.primary ?: SunGold).copy(alpha = if (village == null) 0.17f else 0.10f)
        drawRect(Brush.radialGradient(listOf(glow, Color.Transparent), Offset(size.width * 0.92f, -size.width * 0.05f), size.width * 0.95f), size = Size(size.width, minOf(size.height, size.width)))
        val s = shore ?: return@drawBehind
        val sea = s.image ?: return@drawBehind
        clipRect { drawSea(sea, s.pixel, s.windowHeight - top.floatValue) }
    }
}

internal fun DrawScope.drawSea(sea: ImageBitmap, pixel: Float, bottom: Float) {
    val h = (sea.height * pixel).roundToInt()
    drawImage(sea, dstOffset = IntOffset(0, bottom.roundToInt() - h), dstSize = IntSize((sea.width * pixel).roundToInt(), h), filterQuality = FilterQuality.None)
}
