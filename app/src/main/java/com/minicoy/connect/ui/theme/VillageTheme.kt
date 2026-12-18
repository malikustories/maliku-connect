package com.minicoy.connect.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.motion.rememberSceneTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Each village's emblem, drawn as vector artwork (see EmblemArt and design/emblems). */
enum class VillageSymbol { RedCircle, Arrow, Sparrow, Elephant, Dolphin, Pineapple, Key, Horse, Diamond, Star }

/** A village's colours (primary, secondary, tertiary) and emblem. */
data class VillageTheme(
    val village: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val symbol: VillageSymbol,
) {
    /** The two colours mixed: a gradient from the primary into the secondary. */
    val gradient: List<Color> get() = listOf(primary, lerp(primary, secondary, 0.45f), lerp(primary, secondary, 0.8f))

    /** Text on the gradient: dark on light mixes (yellow, white, lime), white on the rest. */
    val onGradient: Color get() = if (lerp(primary, secondary, 0.4f).luminance() > 0.55f) Color(0xFF111A22) else Color.White

    /** A version of the primary that reads well as an app accent (buttons, links) in each theme. */
    fun accent(dark: Boolean): Color {
        var c = primary
        val bg = if (dark) Color(0xFF0A1620) else Color.White
        var i = 0
        // Nudge towards black (light theme) or white (dark theme) until WCAG AA against the page.
        while (contrast(c, bg) < 4.5f && i < 20) { c = lerp(c, if (dark) Color.White else Color.Black, 0.08f); i++ }
        return c
    }

    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance() + 0.05f; val lb = b.luminance() + 0.05f
        return if (la > lb) la / lb else lb / la
    }
}

object VillageThemes {
    private val white = Color(0xFFFFFFFF)
    private val black = Color(0xFF151515)

    val all: Map<String, VillageTheme> = listOf(
        VillageTheme("Kendiparty", Color(0xFFD7263D), white, Color(0xFF8E1B2A), VillageSymbol.RedCircle),
        VillageTheme("Falessery", Color(0xFFC8102E), black, Color(0xFFFF6B6B), VillageSymbol.Arrow),
        VillageTheme("Kudehi", Color(0xFF5DADE2), white, Color(0xFF1B6FA8), VillageSymbol.Sparrow),
        VillageTheme("Funhilol", Color(0xFFF4C542), Color(0xFF8E9196), white, VillageSymbol.Elephant),
        VillageTheme("Aloodi", Color(0xFFF57C1F), white, Color(0xFFB5520C), VillageSymbol.Dolphin),
        VillageTheme("Sedivalu", Color(0xFFF2C12E), Color(0xFF2E8B3E), Color(0xFF1E5E2A), VillageSymbol.Pineapple),
        VillageTheme("Rammedu", Color(0xFF9BD12E), black, Color(0xFF5E8A12), VillageSymbol.Key),
        // Boduathiri: lemon yellow and black. New Boduathiri: yellow and red. Both carry the horse.
        VillageTheme("Boduathiri", Color(0xFFF5E642), black, Color(0xFF8A7E10), VillageSymbol.Horse),
        VillageTheme("New Boduathiri", Color(0xFFF2C12E), Color(0xFFC8102E), Color(0xFF8E1B2A), VillageSymbol.Horse),
        VillageTheme("Aoumagu", Color(0xFF1E63C8), white, Color(0xFF0E3C82), VillageSymbol.Diamond),
        VillageTheme("Bada", Color(0xFFE85A9B), black, Color(0xFFA3286A), VillageSymbol.Star),
    ).associateBy { it.village }

    fun of(village: String?): VillageTheme? = village?.let { all[it] }
}

/** The village theme in force for the signed-in member (null: app colour, or no village). */
val LocalVillageTheme = compositionLocalOf<VillageTheme?> { null }

/** Parsed emblem paths, cached once per symbol (the artwork is on a 100×100 grid). */
private val emblemCache = HashMap<VillageSymbol, androidx.compose.ui.graphics.Path>()

private fun emblemPath(symbol: VillageSymbol) = emblemCache.getOrPut(symbol) {
    androidx.compose.ui.graphics.vector.PathParser().parsePathString(EmblemArt.paths.getValue(symbol)).toPath().apply {
        fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
    }
}

/** Living emblems move; the arrow plays its archery shot; everything else stays still. */
val VillageSymbol.animated: Boolean
    get() = this == VillageSymbol.Sparrow || this == VillageSymbol.Elephant || this == VillageSymbol.Dolphin ||
        this == VillageSymbol.Horse || this == VillageSymbol.Arrow

/**
 * Draws a village emblem. As a badge: ring in the primary colour, field in the secondary and the
 * symbol in the primary (holes show the field). As a watermark ([tint] set): the bare symbol in one
 * colour. [t] is the scene time in seconds; null draws it still.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVillageEmblem(theme: VillageTheme, badge: Boolean, tint: Color? = null, t: Float? = null) {
    val k = size.minDimension / 100f
    val dx = (size.width - 100f * k) / 2f; val dy = (size.height - 100f * k) / 2f
    withTransform({ translate(dx, dy); scale(k, k, Offset.Zero) }) {
        val ink = tint ?: theme.primary
        if (badge && tint == null) {
            drawCircle(theme.primary, 48f, Offset(50f, 50f))
            drawCircle(theme.secondary, 44f, Offset(50f, 50f))
            // Inside the badge the symbol sits a little smaller, clipped to the field.
            val field = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(50f, 50f), 44f)) }
            clipPath(field) {
                withTransform({ scale(0.68f, 0.68f, Offset(50f, 50f)) }) { drawSymbol(theme, ink, theme.secondary, t) }
            }
        } else {
            drawSymbol(theme, ink, tint?.copy(alpha = 0f) ?: theme.secondary, t)
        }
    }
}

/** One moving part: the area it covers (with a small overlap), where it turns, and how far. */
private class Part(val area: androidx.compose.ui.geometry.Rect, val pivot: Offset, val degrees: Float)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSymbol(theme: VillageTheme, ink: Color, field: Color, t: Float?) {
    val path = emblemPath(theme.symbol)
    if (t == null || !theme.symbol.animated) { drawPath(path, ink); return }
    fun R(l: Float, tp: Float, r: Float, b: Float) = androidx.compose.ui.geometry.Rect(l, tp, r, b)
    when (theme.symbol) {
        // Kudehi sparrow in flight: the wing beats from the shoulder, the tail trims, the bird rises and dips.
        VillageSymbol.Sparrow -> {
            val beat = sin(t * 9f)
            withTransform({ translate(0f, sin(t * 4.5f) * 2.2f); rotate(sin(t * 2.2f) * 4f - 4f, Offset(55f, 50f)) }) {
                drawParts(path, ink, listOf(
                    Part(R(0f, 12f, 52f, 57f), Offset(50f, 54f), 4f + beat * 24f),
                    Part(R(0f, 57f, 47f, 86f), Offset(46f, 62f), sin(t * 9f + 1.2f) * 6f),
                ))
            }
        }
        // Funhilol elephant running: legs stride in turn, the trunk swings, the body bounces.
        VillageSymbol.Elephant -> {
            val stride = sin(t * 6f)
            withTransform({ translate(0f, -kotlin.math.abs(stride) * 1.8f); rotate(stride * 1.5f, Offset(50f, 70f)) }) {
                drawParts(path, ink, listOf(
                    Part(R(0f, 61f, 40f, 92f), Offset(26f, 62f), stride * 11f),
                    Part(R(40f, 61f, 68f, 92f), Offset(55f, 62f), -stride * 11f),
                    Part(R(68f, 50f, 98f, 92f), Offset(76f, 51f), sin(t * 6f + 0.9f) * 8f),
                ))
            }
        }
        // Aloodi: swimming through waves; the body rocks and the tail fin beats.
        VillageSymbol.Dolphin -> {
            withTransform({ translate(0f, sin(t * 2.4f + 1f) * 2.6f); rotate(sin(t * 2.4f) * 7f, Offset(55f, 56f)) }) {
                drawParts(path, ink, listOf(
                    Part(R(66f, 30f, 100f, 78f), Offset(66f, 56f), sin(t * 4.8f) * 6f),
                    Part(R(0f, 28f, 34f, 52f), Offset(33f, 48f), sin(t * 2.4f + 1.6f) * 6f),
                ))
            }
        }
        // Boduathiri horses galloping: the head nods in the gallop rhythm, the mane streams,
        // the ears flick, and speed lines dash past.
        VillageSymbol.Horse -> {
            val g = kotlin.math.abs(sin(t * 5f))
            repeat(3) { i ->
                val run = ((t * 1.6f + i * 0.33f) % 1f)
                val y = 44f + i * 10f
                val x0 = 4f + run * 14f
                drawLine(ink.copy(alpha = ink.alpha * (1f - run) * 0.8f), Offset(x0, y), Offset(x0 + 10f - run * 6f, y), strokeWidth = 1.8f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            withTransform({ translate(2f, -g * 2.4f); rotate((g - 0.5f) * 6f, Offset(55f, 82f)) }) {
                drawParts(path, ink, listOf(
                    Part(R(60f, 18f, 100f, 62f), Offset(63f, 30f), sin(t * 10f) * 4f),
                    Part(R(34f, 12f, 58f, 31f), Offset(47f, 31f), sin(t * 3f) * 5f),
                ))
            }
        }
        // Falessery: an archery shot. The arrow flies in, strikes the target, quivers and settles.
        VillageSymbol.Arrow -> {
            val cycle = 2.8f
            val p = t % cycle
            val tip = Offset(90f, 22f)
            val dir = Offset(0.824f, -0.566f)
            val fly = (p / 0.4f).coerceIn(0f, 1f)
            val eased = fly * fly
            val back = (1f - eased) * 70f
            val fade = if (p > 2.4f) 1f - (p - 2.4f) / 0.4f else 1f
            // The target the arrow lands in, and the burst on impact.
            val hit = (p - 0.4f).coerceAtLeast(0f)
            listOf(4f, 8f, 12f).forEachIndexed { i, r ->
                drawCircle(ink.copy(alpha = ink.alpha * 0.55f * fade), r, tip, style = Stroke(1.4f))
                if (i == 0) drawCircle(ink.copy(alpha = ink.alpha * 0.6f * fade), 1.8f, tip)
            }
            if (p in 0.4f..1.1f) {
                val q = (p - 0.4f) / 0.7f
                drawCircle(ink.copy(alpha = ink.alpha * (1f - q) * 0.7f), 6f + q * 14f, tip, style = Stroke(2f * (1f - q) + 0.4f))
            }
            val wobble = if (p >= 0.4f) 8f * kotlin.math.exp(-hit * 4f) * sin(hit * 32f) else 0f
            withTransform({
                translate(-dir.x * back, -dir.y * back)
                rotate(wobble, tip)
            }) { drawPath(path, ink.copy(alpha = ink.alpha * fade)) }
        }
        else -> drawPath(path, ink)
    }
}

/** Draws the still body (everything outside the parts), then each part turned about its pivot. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawParts(path: androidx.compose.ui.graphics.Path, ink: Color, parts: List<Part>) {
    val rest = androidx.compose.ui.graphics.Path().apply {
        fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        addRect(androidx.compose.ui.geometry.Rect(-20f, -20f, 120f, 120f))
        parts.forEach { addRect(it.area) }
    }
    clipPath(rest) { drawPath(path, ink) }
    parts.forEach { part ->
        // A little overlap past the cut so no seam shows while the part moves.
        val grown = part.area.inflate(3f)
        withTransform({ rotate(part.degrees, part.pivot) }) {
            clipRect(grown.left, grown.top, grown.right, grown.bottom) { drawPath(path, ink) }
        }
    }
}

/** The emblem in a box. Living symbols and the arrow move (unless reduce-motion is on). */
@Composable
fun VillageEmblem(
    theme: VillageTheme,
    size: Dp,
    modifier: Modifier = Modifier,
    phase: Float = 0f,
    animate: Boolean = true,
    badge: Boolean = true,
    tint: Color? = null,
) {
    if (animate && theme.symbol.animated) {
        val time = rememberSceneTime()
        Canvas(modifier.size(size)) { drawVillageEmblem(theme, badge, tint, time.value + phase) }
    } else {
        Canvas(modifier.size(size)) { drawVillageEmblem(theme, badge, tint, null) }
    }
}

/**
 * The village backdrop: the primary and secondary colours mixed into a soft gradient, with the
 * emblem drifting large in the background and a few small copies floating by. Content sits on top.
 */
@Composable
fun VillageBackdrop(theme: VillageTheme, modifier: Modifier = Modifier, emblemSize: Dp = 120.dp, minis: Boolean = true, content: @Composable BoxScope.() -> Unit = {}) {
    val time = rememberSceneTime()
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.clipToBounds().drawBehind {
            drawRect(Brush.linearGradient(theme.gradient, start = Offset.Zero, end = Offset(size.width, size.height)))
            // Soft tertiary glow that slowly circles.
            val t = time.value
            val c = Offset(size.width * (0.5f + 0.3f * cos(t * 0.25f)), size.height * (0.5f + 0.3f * sin(t * 0.25f)))
            drawCircle(Brush.radialGradient(listOf(theme.tertiary.copy(alpha = 0.28f), Color.Transparent), c, size.minDimension * 0.8f), size.minDimension * 0.8f, c)
            // Fine ripple rings, like the lagoon.
            repeat(2) { k ->
                val p = ((t * 0.18f + k * 0.5f) % 1f)
                drawCircle(Color.White.copy(alpha = 0.14f * (1f - p)), radius = size.maxDimension * (0.15f + 0.6f * p),
                    center = Offset(size.width * 0.82f, size.height * 0.4f), style = Stroke(1.5.dp.toPx()))
            }
        },
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat().takeIf { it < 100000f } ?: 400f
        VillageEmblem(theme, emblemSize, Modifier.align(Alignment.CenterEnd).graphicsLayer { alpha = 0.30f; translationX = emblemSize.toPx() * 0.15f },
            badge = false, tint = theme.onGradient)
        // (Small drifting copies removed: only the living emblems move, in place.)
        if (false && minis) repeat(2) { i ->
            val drift = time.value * (10f + i * 6f) + i * 140f
            VillageEmblem(
                theme, emblemSize * 0.28f,
                Modifier.align(Alignment.TopStart).graphicsLayer {
                    alpha = 0.22f
                    translationX = (drift % (widthPx + 200f)) - 100f
                    translationY = heightPx * (0.12f + 0.45f * i) + sin(time.value * 0.8f + i) * 10f
                },
                phase = i * 1.7f,
                badge = false, tint = theme.onGradient,
            )
        }
        content()
    }
}



/**
 * Full-screen page background in the village theme: the page colour, a faint wash of the
 * primary and secondary from the top corner, and the emblem silhouette slowly drifting large
 * in the lower corner. Very low contrast so reading is never affected.
 */
@Composable
fun VillagePageBackground(theme: VillageTheme) {
    val page = androidx.compose.material3.MaterialTheme.colorScheme.background
    val dark = LocalDarkTheme.current
    val second = if (theme.secondary.luminance() > 0.9f || theme.secondary.luminance() < 0.02f) theme.tertiary else theme.secondary
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            drawRect(page)
            drawRect(Brush.linearGradient(
                listOf(theme.primary.copy(alpha = if (dark) 0.16f else 0.14f), second.copy(alpha = if (dark) 0.08f else 0.07f), Color.Transparent),
                start = Offset(size.width, 0f), end = Offset(0f, size.height * 0.75f),
            ))
        },
    ) {
        val w = maxWidth
        VillageEmblem(
            theme, w * 0.9f,
            Modifier.align(Alignment.BottomEnd).graphicsLayer {
                alpha = if (dark) 0.08f else 0.09f
                translationX = size.width * 0.22f
                translationY = size.height * 0.06f
            },
            animate = true, badge = false, tint = theme.primary,
        )
    }
}
