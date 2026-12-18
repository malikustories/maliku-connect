package com.minicoy.connect.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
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
val CardShape = RoundedCornerShape(24.dp)

/**
 * The one card treatment used everywhere: a soft navy-tinted shadow on cream; on the Night Lagoon,
 * where shadows disappear, a hairline moonlit edge instead. Clips to [shape]; add your own background.
 */
fun Modifier.islandCard(shape: Shape = CardShape, elevation: Dp = 12.dp): Modifier = composed {
    if (LocalDarkTheme.current) {
        this.clip(shape).border(1.dp, Color.White.copy(alpha = 0.07f), shape)
    } else {
        this.shadow(elevation, shape, ambientColor = OceanNavy.copy(alpha = 0.06f), spotColor = OceanNavy.copy(alpha = 0.09f))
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
 * Selectable pill used for filters and pickers. Colours cross-fade on selection, it squashes under
 * the finger, and an optional icon stays gently animated.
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
    minHeight: Dp = 40.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val onAccent = if (accent == scheme.secondary) scheme.onSecondary else Color.White
    val container by animateColorAsState(if (selected) accent else scheme.surface, tween(260, easing = Motion.EaseSmooth), label = "chip-bg")
    val edge by animateColorAsState(if (selected) accent else scheme.outline, tween(260), label = "chip-edge")
    val content by animateColorAsState(if (selected) onAccent else scheme.onSurface, tween(260), label = "chip-fg")
    val iconTint by animateColorAsState(if (selected) onAccent else accent, tween(260), label = "chip-icon")
    Row(
        modifier
            .semantics { this.selected = selected }
            .pressScale(0.94f)
            .heightIn(min = minHeight)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, edge, CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) AnimatedIcon(icon, motion, iconTint, Modifier.size(18.dp), intensity = 0.7f)
        Text(label, style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Round back/close button for screen headers: 48dp target, soft fill, squash on press. */
@Composable
fun TopBarButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(48.dp)
            .pressScale(0.9f)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = contentDescription, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        }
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
 * Primary floating action: pops in once when its screen appears, squashes on press and folds
 * to an icon while scrolling.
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
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    shown.targetState = visible
    AnimatedVisibility(
        visibleState = shown,
        enter = scaleIn(tween(420, easing = Motion.EaseSmooth), initialScale = 0.6f) + fadeIn(tween(220)),
        exit = androidx.compose.animation.scaleOut(tween(200), targetScale = 0.6f) + androidx.compose.animation.fadeOut(tween(160)),
        modifier = modifier.align(Alignment.BottomEnd).padding(Spacing.m),
    ) {
        ExtendedFloatingActionButton(
            onClick = onClick,
            expanded = expanded,
            icon = { Icon(icon, contentDescription = null) },
            text = { Text(text, style = MaterialTheme.typography.labelLarge) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp, pressedElevation = 2.dp),
            modifier = Modifier.pressScale(0.94f),
        )
    }
}
