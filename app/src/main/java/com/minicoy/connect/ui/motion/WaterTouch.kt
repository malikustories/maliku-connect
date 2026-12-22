package com.minicoy.connect.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlinx.coroutines.launch

/**
 * What any tappable thing does under a finger, app-wide: it gives a little, and rings of water
 * spread from the touch. Set once as the theme's indication, so no screen has to ask for it.
 */
data class WaterTouch(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = WaterNode(interactionSource, color)
}

private class WaterNode(private val source: InteractionSource, private val color: Color) : Modifier.Node(), DrawModifierNode {
    private val give = Animatable(0f)
    private val spread = Animatable(1f)
    private var at = Offset.Zero

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { touch ->
                when (touch) {
                    is PressInteraction.Press -> {
                        at = touch.pressPosition
                        launch { give.animateTo(1f, tween(90)) }
                        launch { spread.snapTo(0f); spread.animateTo(1f, tween(620, easing = Motion.EaseOutQuart)) }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> launch { give.animateTo(0f, spring(dampingRatio = 0.40f, stiffness = 520f)) }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val g = give.value
        val p = spread.value
        // Big rows give less than small keys, so the edge always moves by about the same distance.
        val k = 1f - g * (5.dp.toPx() / size.maxDimension.coerceAtLeast(1f)).coerceAtMost(0.06f)
        scale(k, k) { this@draw.drawContent() }
        if (g > 0.01f) drawRect(color.copy(alpha = 0.07f * g.coerceIn(0f, 1f)))
        if (p < 1f) {
            val far = hypot(maxOf(at.x, size.width - at.x), maxOf(at.y, size.height - at.y)).coerceAtMost(170.dp.toPx())
            repeat(2) { i ->
                val q = (p * 1.2f - i * 0.2f).coerceIn(0f, 1f)
                if (q > 0f) drawCircle(color, far * q, at, alpha = (1f - q) * (if (i == 0) 0.42f else 0.28f), style = Stroke((4f * (1f - q) + 0.6f).dp.toPx()))
            }
        }
    }
}
