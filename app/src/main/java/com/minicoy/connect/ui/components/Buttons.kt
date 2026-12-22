package com.minicoy.connect.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.motion.TapFx
import com.minicoy.connect.ui.motion.TapFxState
import com.minicoy.connect.ui.motion.rememberTapFx
import com.minicoy.connect.ui.motion.tapFxContent
import com.minicoy.connect.ui.motion.tapFxScene
import com.minicoy.connect.ui.motion.tapFxTide
import com.minicoy.connect.ui.theme.LocalDarkTheme
import com.minicoy.connect.ui.theme.SunGold

/**
 * The app's buttons. They take the same parameters as Material's, so a screen only has to import
 * them from here. Filled ones are solid keys with a real edge: they sink under the finger and spring
 * back. Every button also plays a small scene of its own when tapped ([TapFx]).
 */
private val ButtonShape = RoundedCornerShape(18.dp)
private val ButtonPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp)

/** Remembers where the finger landed, for scenes that start there. */
private fun Modifier.noteTouch(s: TapFxState) = pointerInput(s) {
    awaitEachGesture { s.at = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position }
}

/** A solid key: [face] on top of a darker [edge], sinking by [depth] while pressed. */
@Composable
private fun Modifier.key(source: MutableInteractionSource, shape: Shape, face: Color, edge: Color, depth: Dp, border: BorderStroke?, enabled: Boolean): Modifier {
    val pressed by source.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed && enabled) 1f else 0f, if (pressed) tween(70) else spring(dampingRatio = 0.38f, stiffness = 620f), label = "sink")
    val top by animateColorAsState(face, tween(220), label = "face")
    val side by animateColorAsState(edge, tween(220), label = "edge")
    return this
        .drawBehind {
            val d = depth.toPx()
            val outline = shape.createOutline(Size(size.width, size.height - d), layoutDirection, this)
            translate(top = d) { drawOutline(outline, side) }
        }
        .padding(bottom = depth)
        .graphicsLayer { translationY = depth.toPx() * sink; val k = 1f - 0.012f * sink; scaleX = k }
        .clip(shape)
        .background(top)
        .drawBehind {
            // Light from above, fading down the face, with a thin bright rim.
            if (depth > 0.dp) {
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.Transparent), endY = size.height * 0.75f))
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.Transparent), endY = 2.5.dp.toPx()))
            }
        }
        .then(if (border != null) Modifier.border(border, shape) else Modifier)
}

private fun edgeOf(face: Color, dark: Boolean) = lerp(face, if (dark) Color(0xFF020A10) else Color(0xFF082C40), if (face.luminance() > 0.75f) 0.14f else if (dark) 0.42f else 0.34f)

@Composable
private fun KeyButton(
    onClick: () -> Unit, modifier: Modifier, enabled: Boolean, shape: Shape, face: Color, ink: Color, depth: Dp, border: BorderStroke?,
    padding: PaddingValues, fx: TapFx?, sceneColor: Color, minHeight: Dp, content: @Composable RowScope.() -> Unit,
) {
    val tap = rememberTapFx(fx)
    val source = remember { MutableInteractionSource() }
    val fg by animateColorAsState(ink, tween(220), label = "ink")
    Box(
        modifier
            .tapFxScene(tap, sceneColor)
            .noteTouch(tap)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) { tap.fire(); onClick() }
            .key(source, shape, face, if (face.alpha < 0.99f) Color.Transparent else edgeOf(face, LocalDarkTheme.current), depth, border, enabled)
            .tapFxTide(tap, if (ink.luminance() > 0.5f) Color.White else sceneColor)
            .defaultMinSize(minWidth = 58.dp, minHeight = minHeight - depth)
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                Row(Modifier.tapFxContent(tap), Arrangement.Center, Alignment.CenterVertically, content)
            }
        }
    }
}

@Composable
fun Button(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = ButtonShape,
    colors: ButtonColors = ButtonDefaults.buttonColors(), contentPadding: PaddingValues = ButtonPadding, fx: TapFx? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val off = lerp(MaterialTheme.colorScheme.surfaceContainerHigh, colors.containerColor, 0.22f)
    KeyButton(
        onClick, modifier, enabled, shape, if (enabled) colors.containerColor else off,
        if (enabled) colors.contentColor else MaterialTheme.colorScheme.onSurfaceVariant, 4.dp, null, contentPadding, fx, colors.containerColor, 48.dp, content,
    )
}

@Composable
fun FilledTonalButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = ButtonShape,
    contentPadding: PaddingValues = ButtonPadding, fx: TapFx? = null, content: @Composable RowScope.() -> Unit,
) {
    val s = MaterialTheme.colorScheme
    KeyButton(onClick, modifier, enabled, shape, s.primaryContainer, if (enabled) s.onPrimaryContainer else s.onSurfaceVariant, 4.dp, null, contentPadding, fx, s.primary, 48.dp, content)
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = ButtonShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary), border: BorderStroke? = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
    contentPadding: PaddingValues = ButtonPadding, fx: TapFx? = null, content: @Composable RowScope.() -> Unit,
) {
    val s = MaterialTheme.colorScheme
    val face = if (colors.containerColor.alpha < 0.99f) lerp(s.surface, colors.contentColor, colors.containerColor.alpha.coerceAtMost(0.2f)) else colors.containerColor
    KeyButton(onClick, modifier, enabled, shape, face, if (enabled) colors.contentColor else s.onSurfaceVariant.copy(alpha = 0.6f), 3.dp, border, contentPadding, fx, s.primary, 48.dp, content)
}

@Composable
fun TextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = ButtonShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(), contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    fx: TapFx? = null, content: @Composable RowScope.() -> Unit,
) {
    val tap = rememberTapFx(fx)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 700f), label = "press")
    val ink = if (enabled) colors.contentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    Box(
        modifier
            .tapFxScene(tap, ink)
            .noteTouch(tap)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) { tap.fire(); onClick() }
            .graphicsLayer { val k = 1f - 0.07f * press; scaleX = k; scaleY = k }
            .clip(shape)
            .drawBehind { if (press > 0.01f) drawRect(ink.copy(alpha = 0.12f * press.coerceIn(0f, 1f))) }
            .tapFxTide(tap, ink)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { Row(Modifier.tapFxContent(tap), Arrangement.Center, Alignment.CenterVertically, content) }
        }
    }
}

/** An icon you can tap. It leans away from the finger and plays its scene. */
@Composable
fun IconButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    fx: TapFx? = null, content: @Composable () -> Unit,
) {
    val tap = rememberTapFx(fx, icon = true)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.4f, stiffness = 800f), label = "press")
    val base = colors.contentColor.let { if (it == Color.Unspecified) LocalContentColor.current else it }
    val ink = if (enabled) base else base.copy(alpha = 0.38f)
    val glow = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .defaultMinSize(48.dp, 48.dp)
            .noteTouch(tap)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) { tap.fire(); onClick() }
            .drawBehind { if (press > 0.01f) drawCircle(glow.copy(alpha = 0.16f * press.coerceIn(0f, 1f)), size.minDimension * (0.28f + 0.16f * press)) },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(24.dp).tapFxScene(tap, glow))
        CompositionLocalProvider(LocalContentColor provides ink) {
            Box(Modifier.graphicsLayer { val k = 1f - 0.16f * press; scaleX = k; scaleY = k }.tapFxContent(tap)) { content() }
        }
    }
}

@Composable
private fun KeyIcon(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, shape: Shape, face: Color, ink: Color, fx: TapFx?, content: @Composable () -> Unit) {
    val tap = rememberTapFx(fx, icon = true)
    val source = remember { MutableInteractionSource() }
    val scene = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .tapFxScene(tap, scene)
            .noteTouch(tap)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) { tap.fire(); onClick() }
            .key(source, shape, if (enabled) face else lerp(MaterialTheme.colorScheme.surfaceContainerHigh, face, 0.3f), if (face.alpha < 0.99f) Color.Transparent else edgeOf(face, LocalDarkTheme.current), 3.dp, null, enabled)
            .defaultMinSize(40.dp, 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) ink else ink.copy(alpha = 0.5f)) { Box(Modifier.tapFxContent(tap)) { content() } }
    }
}

@Composable
fun FilledIconButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = CircleShape,
    colors: IconButtonColors = IconButtonDefaults.filledIconButtonColors(), fx: TapFx? = null, content: @Composable () -> Unit,
) = KeyIcon(onClick, modifier, enabled, shape, colors.containerColor, colors.contentColor, fx, content)

@Composable
fun FilledTonalIconButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = CircleShape,
    colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
    fx: TapFx? = null, content: @Composable () -> Unit,
) = KeyIcon(onClick, modifier, enabled, shape, colors.containerColor, colors.contentColor, fx, content)

/** On/off as sunrise: a grey shell on wet sand rolls across the lagoon and lights up. */
@Composable
fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val tap = rememberTapFx(TapFx.Sunrise)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val p by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 380f), label = "switch")
    val stretch by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "stretch")
    val off = scheme.surfaceContainerHighest; val on = scheme.primary; val edge = scheme.outline
    val hands = if (onCheckedChange != null) Modifier.toggleable(checked, source, null, enabled, Role.Switch) { if (it) tap.fire(); onCheckedChange(it) } else Modifier
    Box(modifier.then(hands).defaultMinSize(minWidth = 56.dp, minHeight = 48.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(54.dp, 32.dp)) {
            val q = p.coerceIn(-0.1f, 1.1f)
            val r = size.height / 2f
            drawRoundRect(lerp(off, on, q.coerceIn(0f, 1f)), cornerRadius = CornerRadius(r))
            drawRoundRect(edge, cornerRadius = CornerRadius(r), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()), alpha = 1f - q.coerceIn(0f, 1f))
            val tr = r - 4.dp.toPx()
            val cx = r + (size.width - 2 * r) * q
            val wide = tr + 5.dp.toPx() * stretch
            val left = (cx - wide).coerceAtLeast(4.dp.toPx()); val w = (wide * 2).coerceAtMost(size.width - 8.dp.toPx())
            drawRoundRect(Color.Black.copy(alpha = 0.16f), Offset(left.coerceAtMost(size.width - w - 4.dp.toPx()), r - tr + 1.5.dp.toPx()), Size(w, tr * 2), CornerRadius(tr))
            drawRoundRect(lerp(Color.White, SunGold, q.coerceIn(0f, 1f) * 0.85f), Offset(left.coerceAtMost(size.width - w - 4.dp.toPx()), r - tr), Size(w, tr * 2), CornerRadius(tr))
        }
        Box(Modifier.size(34.dp, 26.dp).tapFxScene(tap, SunGold))
    }
}
