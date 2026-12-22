package com.minicoy.connect.ui.components

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.motion.ToyKind
import com.minicoy.connect.ui.motion.drawToy
import com.minicoy.connect.ui.motion.rememberReduceMotion
import com.minicoy.connect.ui.sea.LocalShore
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * How far something has been pulled out: 0 closed, 1 open. It follows the finger exactly, resists
 * when pulled too far, and lets go with a spring that keeps the speed of the throw.
 */
class DragOutState internal constructor(open: Boolean) {
    internal val pull = Animatable(if (open) 1f else 0f)
    var open by mutableStateOf(open); internal set
    val progress get() = pull.value
}

@Composable
fun rememberDragOutState(open: Boolean = false): DragOutState {
    var saved by rememberSaveable { mutableStateOf(open) }
    val s = remember { DragOutState(saved) }
    LaunchedEffect(s.open) { saved = s.open }
    return s
}

/**
 * Content that is dragged out from under a card like a drawer. The part below the fold hangs from
 * its top edge and swings flat as it comes out; the tab at the bottom can be pulled or tapped.
 */
@Composable
fun DragOut(
    state: DragOutState,
    modifier: Modifier = Modifier,
    openLabel: String = "Pull to see more",
    closeLabel: String = "Push back",
    tint: Color = MaterialTheme.colorScheme.primary,
    quiet: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val still = rememberReduceMotion()
    val shore = LocalShore.current
    val full = remember { mutableFloatStateOf(1f) }
    fun settle(to: Boolean, speed: Float = 0f) {
        if (to != state.open) haptics.performHapticFeedback(if (to) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.GestureEnd)
        state.open = to
        shore?.wave(if (to) 34f else -24f)
        scope.launch {
            if (still) state.pull.snapTo(if (to) 1f else 0f)
            else state.pull.animateTo(if (to) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = 260f), initialVelocity = speed / full.floatValue)
        }
    }
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().clipToBounds().layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                full.floatValue = p.height.toFloat().coerceAtLeast(1f)
                val h = (p.height * state.pull.value).roundToInt().coerceAtLeast(0)
                layout(p.width, h) { p.place(0, minOf(0, h - p.height) / 3) }
            }.graphicsLayer {
                val q = state.pull.value.coerceIn(0f, 1.2f)
                transformOrigin = TransformOrigin(0.5f, 0f)
                cameraDistance = 16f
                rotationX = -(1f - q) * 62f
                alpha = (q * 1.6f).coerceIn(0f, 1f)
                scaleY = if (q > 1f) 1f + (q - 1f) * 0.6f else 1f
            },
        ) { Column(Modifier.fillMaxWidth(), content = content) }
        PullTab(
            Modifier.fillMaxWidth()
                .draggable(
                    rememberDraggableState { dy ->
                        val v = state.pull.value
                        // Past the end it stretches less and less.
                        val give = if ((v >= 1f && dy > 0) || (v <= 0f && dy < 0)) 0.25f else 1f
                        scope.launch { state.pull.snapTo((v + dy * give / full.floatValue).coerceIn(-0.05f, 1.16f)) }
                    },
                    Orientation.Vertical,
                    onDragStopped = { v -> settle(if (kotlin.math.abs(v) > 500f) v > 0 else state.pull.value > 0.42f, v) },
                )
                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { settle(!state.open) }
                .semantics { stateDescription = if (state.open) "Open" else "Closed" },
            state, if (state.open) closeLabel else openLabel, tint, quiet,
        )
    }
}

/** The tab you pull: an arrow that turns over with the drawer, on a short rope that tightens. */
@Composable
private fun PullTab(modifier: Modifier, state: DragOutState, label: String, tint: Color, quiet: Boolean) {
    // Where many drawers sit together, a grip that bends with the pull says enough.
    if (quiet) {
        Box(modifier.heightIn(min = 34.dp).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(44.dp, 16.dp).drawBehind {
                val q = state.progress.coerceIn(0f, 1.1f)
                val dip = 4.5.dp.toPx() * (1f - 2f * q)
                val path = Path().apply { moveTo(3.dp.toPx(), center.y - dip); lineTo(center.x, center.y + dip); lineTo(size.width - 3.dp.toPx(), center.y - dip) }
                drawPath(path, tint, alpha = 0.8f, style = Stroke(3.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            })
        }
        return
    }
    Box(modifier.heightIn(min = 44.dp).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(22.dp).drawBehind {
                val q = state.progress.coerceIn(0f, 1f)
                val c = center; val w = 6.dp.toPx(); val h = 3.5.dp.toPx() * (1f - 2f * q)
                val path = Path().apply { moveTo(c.x - w, c.y - h); lineTo(c.x, c.y + h); lineTo(c.x + w, c.y - h) }
                drawPath(path, tint, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            })
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint, modifier = Modifier.padding(start = 4.dp, end = 8.dp))
        }
    }
}

/** Long text that shows its first [lines] and drags out the rest. Short text is just text. */
@Composable
fun DragOutText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, lines: Int = 6, tint: Color = MaterialTheme.colorScheme.primary) {
    // Where the first lines end, once laid out.
    var cut by remember(text) { mutableStateOf(-1) }
    val state = rememberDragOutState()
    Column(modifier) {
        Text(
            if (cut > 0) text.substring(0, cut).trimEnd() else text, style = style, color = color,
            maxLines = if (cut > 0) Int.MAX_VALUE else lines,
            onTextLayout = { r -> if (cut < 0) cut = if (r.hasVisualOverflow && r.lineCount >= lines) r.getLineEnd(lines - 1, visibleEnd = false).coerceIn(1, text.length) else 0 },
        )
        if (cut in 1 until text.length) DragOut(state, openLabel = "Pull to read on", tint = tint) {
            Text(text.substring(cut).trimStart('\n'), style = style, color = color)
        }
    }
}

// ---------------------------------------------------------------------- sheets

/** Bottom sheet whose contents swing up into place as it is dragged out. Same use as Material's. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val swing = remember { Animatable(0f) }
    val still = rememberReduceMotion()
    val shore = LocalShore.current
    LaunchedEffect(Unit) {
        shore?.wave(60f)
        if (still) swing.snapTo(1f) else { delay(60); swing.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 170f)) }
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.let { if (com.minicoy.connect.ui.theme.LocalDarkTheme.current) MaterialTheme.colorScheme.surface else it },
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { SheetHandle(sheetState) },
    ) {
        Column(
            Modifier.fillMaxWidth().graphicsLayer {
                val q = swing.value
                transformOrigin = TransformOrigin(0.5f, 0f)
                cameraDistance = 18f
                rotationX = -(1f - q) * 34f
                translationY = (1f - q) * 90.dp.toPx()
                alpha = (q * 1.5f).coerceIn(0f, 1f)
            },
            content = content,
        )
    }
}

/** A grip that stretches with the speed of the pull. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetHandle(sheet: SheetState) {
    val color = MaterialTheme.colorScheme.primary
    val last = remember { floatArrayOf(Float.NaN, 0f) }
    Box(Modifier.fillMaxWidth().heightIn(min = 30.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(64.dp, 18.dp).drawBehind {
            val now = runCatching { sheet.requireOffset() }.getOrDefault(0f)
            val moved = if (last[0].isNaN()) 0f else now - last[0]
            last[0] = now; last[1] += (moved - last[1]) * 0.35f
            val pull = (last[1] / 26f).coerceIn(-1f, 1f)
            val w = 46.dp.toPx() * (1f - 0.35f * kotlin.math.abs(pull)); val t = 5.dp.toPx() * (1f + 1.2f * kotlin.math.abs(pull))
            // Bends into a smile when pushed down, a frown when pulled up.
            val path = Path().apply { moveTo(center.x - w / 2, center.y); quadraticTo(center.x, center.y - pull * 12.dp.toPx(), center.x + w / 2, center.y) }
            drawPath(path, color, alpha = 0.75f, style = Stroke(t.coerceAtMost(9.dp.toPx()), cap = StrokeCap.Round))
        })
    }
}

// ---------------------------------------------------------------------- menus

private class MenuOrder { var next = 0 }
private val LocalMenuOrder = staticCompositionLocalOf<MenuOrder?> { null }

/** Drop-down whose rows are dealt out one after another from the corner. Same use as Material's. */
@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.material3.DropdownMenu(
        expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier,
        shape = RoundedCornerShape(22.dp), containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp, shadowElevation = 14.dp,
    ) { CompositionLocalProvider(LocalMenuOrder provides remember(expanded) { MenuOrder() }) { content() } }
}

@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null, enabled: Boolean = true,
) {
    val order = LocalMenuOrder.current
    val index = remember { order?.let { it.next++ } ?: 0 }
    val p = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(Unit) { delay(index * 38L); p.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 420f)) }
    androidx.compose.material3.DropdownMenuItem(
        text = text, onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onClick() },
        modifier = modifier.graphicsLayer {
            transformOrigin = TransformOrigin(1f, 0f); cameraDistance = 14f
            rotationY = (1f - p.value) * -70f; translationX = (1f - p.value) * 40.dp.toPx(); alpha = p.value.coerceIn(0f, 1f)
        },
        leadingIcon = leadingIcon, trailingIcon = trailingIcon, enabled = enabled, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
    )
}

// ---------------------------------------------------------------------- dialogs

/** Dialog that tips up out of the page. Same use as Material's. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null, title: (@Composable () -> Unit)? = null, text: (@Composable () -> Unit)? = null,
) {
    val p = remember { Animatable(0f) }
    val still = rememberReduceMotion()
    LaunchedEffect(Unit) { if (still) p.snapTo(1f) else p.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 330f)) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest, confirmButton = confirmButton, dismissButton = dismissButton, title = title, text = text,
        modifier = modifier.graphicsLayer {
            val q = p.value
            transformOrigin = TransformOrigin(0.5f, 1f); cameraDistance = 16f
            rotationX = (1f - q) * 38f; val k = 0.84f + 0.16f * q; scaleX = k; scaleY = k; translationY = (1f - q) * 60.dp.toPx(); alpha = (q * 1.6f).coerceIn(0f, 1f)
        },
        shape = RoundedCornerShape(30.dp), containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp,
    )
}

// ---------------------------------------------------------------------- pull to refresh

/** Pull to refresh with a lifebuoy: it rolls down as you pull and spins in the surf while loading. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToRefreshBox(isRefreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val state = rememberPullToRefreshState()
    val shore = LocalShore.current
    val haptics = LocalHapticFeedback.current
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate); shore?.wave(110f); onRefresh() },
        modifier = modifier, state = state,
        indicator = { Box(Modifier.align(Alignment.TopCenter)) { Lifebuoy(state, isRefreshing) } },
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Lifebuoy(state: PullToRefreshState, refreshing: Boolean) {
    val time = com.minicoy.connect.ui.motion.rememberIdleTime()
    val base = MaterialTheme.colorScheme.surface
    Box(Modifier.size(58.dp).graphicsLayer {
        val f = state.distanceFraction
        translationY = (f.coerceAtMost(1.6f) * 84.dp.toPx()) - 66.dp.toPx()
        alpha = (f * 2f).coerceIn(0f, 1f)
        val t = time.value
        rotationZ = if (refreshing) t * 330f else f * 300f
        if (refreshing) translationY += kotlin.math.sin(t * 6f) * 5.dp.toPx()
    }.drawBehind {
        drawCircle(Color.Black.copy(alpha = 0.10f), size.minDimension * 0.44f, center + Offset(0f, 3.dp.toPx()))
        drawCircle(base, size.minDimension * 0.44f)
        drawToy(ToyKind.Buoy, center, size.minDimension * 0.36f, 0f)
    })
}
