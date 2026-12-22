package com.minicoy.connect.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.minicoy.connect.ui.motion.TapFx
import com.minicoy.connect.ui.motion.rememberIdleTime
import com.minicoy.connect.ui.motion.rememberTapFx
import com.minicoy.connect.ui.motion.tapFxContent
import com.minicoy.connect.ui.motion.tapFxScene
import kotlin.math.sin
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.motion.AnimatedIcon
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.motion.Motion
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.theme.LocalDarkTheme
import com.minicoy.connect.ui.theme.OceanNavy
import com.minicoy.connect.ui.theme.Spacing

/** The app's card shape. */
val CardShape = RoundedCornerShape(26.dp)

/**
 * The one card treatment used everywhere: a warm shadow on the sand; on the night beach,
 * where shadows disappear, a hairline moonlit edge instead. Clips to [shape]; add your own background.
 */
fun Modifier.islandCard(shape: Shape = CardShape, elevation: Dp = 12.dp): Modifier = composed {
    if (LocalDarkTheme.current) {
        this.clip(shape).border(1.dp, Color.White.copy(alpha = 0.09f), shape)
    } else {
        this.shadow(elevation, shape, ambientColor = Color(0xFF8A5A1C).copy(alpha = 0.10f), spotColor = OceanNavy.copy(alpha = 0.16f))
            .clip(shape)
    }
}

/** Surface card with press feedback and a click target, for list rows and tiles. */
fun Modifier.islandSurface(onClick: (() -> Unit)? = null, shape: Shape = CardShape, pressed: Float = 0.98f): Modifier = composed {
    val base = this.pressScale(pressed).islandCard(shape).background(MaterialTheme.colorScheme.surface)
    if (onClick != null) base.clickable(onClick = onClick) else base
}

/** Keeps reading content at a comfortable width on tablets and in landscape. */
fun Modifier.readableWidth(max: Dp = Spacing.readableWidth): Modifier = this.widthIn(max = max).fillMaxWidth()

/**
 * Selectable key used for filters and pickers. The chosen one stands up in colour, the others lie
 * flat; each hops when picked, and an optional icon stays gently animated.
 */
@Composable
fun IslandChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    motion: IconMotion = IconMotion.None,
    accent: Color = MaterialTheme.colorScheme.secondary,
    minHeight: Dp = 42.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val tap = rememberTapFx()
    val onAccent = if (accent == scheme.secondary) scheme.onSecondary else Color.White
    val container by animateColorAsState(if (selected) accent else scheme.surface, tween(260, easing = Motion.EaseSmooth), label = "chip-bg")
    val edge by animateColorAsState(if (selected) lerp(accent, if (LocalDarkTheme.current) Color(0xFF020A10) else Color(0xFF6B4A1C), 0.42f) else scheme.outline, tween(260), label = "chip-edge")
    val content by animateColorAsState(if (selected) onAccent else scheme.onSurface, tween(260), label = "chip-fg")
    val iconTint by animateColorAsState(if (selected) onAccent else accent, tween(260), label = "chip-icon")
    val up by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.38f, stiffness = 420f), label = "chip-up")
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .semantics { this.selected = selected }
            .pressScale(0.93f)
            .tapFxScene(tap, accent)
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { tap.fire(); onClick() }
            .drawBehind {
                val d = 3.dp.toPx() * up.coerceIn(0f, 1.4f)
                if (d > 0.2f) drawRoundRect(edge, topLeft = Offset(0f, 1f), size = size, cornerRadius = CornerRadius(16.dp.toPx()))
            }
            .graphicsLayer { translationY = -3.dp.toPx() * up }
            .heightIn(min = minHeight)
            .clip(shape)
            .background(container)
            .border(1.dp, edge, shape)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) AnimatedIcon(icon, motion, iconTint, Modifier.size(18.dp), intensity = 0.7f)
        Text(label, style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.tapFxContent(tap))
    }
}

/** Round back/close key for screen headers: 48dp target, sinks when pressed. */
@Composable
fun TopBarButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        FilledTonalIconButton(
            onClick = onClick, enabled = enabled, modifier = Modifier.size(43.dp, 46.dp), shape = RoundedCornerShape(16.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = scheme.surface, contentColor = scheme.onSurface),
            fx = TapFx.Sail,
        ) { Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp)) }
    }
}

/** Section label above a group of cards, with an optional action on the right. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = Spacing.screen).heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

/**
 * Primary floating action. It drops in on a spring, rides a gentle swell while it waits, and folds
 * to its icon as you scroll.
 */
@Composable
fun BoxScope.IslandFab(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    visible: Boolean = true,
) {
    val time = rememberIdleTime()
    val p by animateFloatAsState(if (visible) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 260f), label = "fab")
    val shown = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown.value = true }
    val enter by animateFloatAsState(if (shown.value) 1f else 0f, spring(dampingRatio = 0.46f, stiffness = 200f), label = "fab-in")
    if (p < 0.02f && !visible) return
    Button(
        onClick = onClick,
        fx = TapFx.forLabel(text),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 18.dp),
        modifier = modifier.align(Alignment.BottomEnd).padding(Spacing.m).heightIn(min = 60.dp).graphicsLayer {
            val k = (p * enter).coerceAtLeast(0f)
            scaleX = 0.5f + 0.5f * k; scaleY = scaleX; alpha = (k * 1.4f).coerceIn(0f, 1f)
            translationY = (1f - k) * 90.dp.toPx() + sin(time.value * 1.6f) * 2.5.dp.toPx()
            rotationZ = sin(time.value * 1.1f) * 0.9f
        },
    ) {
        Icon(icon, contentDescription = if (expanded) null else text, modifier = Modifier.size(24.dp))
        AnimatedVisibility(expanded, enter = expandHorizontally(spring(0.7f, 320f)) + fadeIn(), exit = shrinkHorizontally(spring(0.9f, 400f)) + fadeOut()) {
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        }
    }
}
