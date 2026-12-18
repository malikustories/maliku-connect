package com.minicoy.connect.ui.motion

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.theme.LocalDarkTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val SunGold = Color(0xFFF2B33D)
private val DayTrack = Color(0xFFF1E4C6)
private val DayTrackEdge = Color(0xFFE2D2AC)
private val NightTrack = Color(0xFF1A2D3B)
private val NightTrackEdge = Color(0xFF2A4152)
private val MoonFace = Color(0xFFE6EEF0)

/**
 * Sun/moon switch for the light and Night Lagoon themes. Tapping it switches the theme with a
 * circular reveal that grows from the centre of this switch ([ThemeRevealHost]).
 * The sun's rays turn slowly and the night stars twinkle while it sits idle.
 */
@Composable
fun ThemeToggle(modifier: Modifier = Modifier, compact: Boolean = false) {
    val dark = LocalDarkTheme.current
    val switcher = LocalThemeSwitcher.current
    // Where the reveal starts: kept in a plain holder so moving the switch never recomposes it.
    val center = remember { floatArrayOf(0f, 0f) }
    val p by animateFloatAsState(
        if (dark) 1f else 0f,
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "toggle",
    )
    val interaction = remember { MutableInteractionSource() }
    val time = rememberIdleTime()
    val w = if (compact) 52.dp else 60.dp
    val h = if (compact) 30.dp else 34.dp

    Box(
        modifier
            .minimumInteractiveComponentSize()
            .semantics {
                contentDescription = "Dark theme"
                stateDescription = if (dark) "On" else "Off"
            }
            .toggleable(
                value = dark,
                interactionSource = interaction,
                indication = null,
                role = Role.Switch,
                onValueChange = { on -> switcher?.switchTo(on, Offset(center[0], center[1])) },
            )
            .pressScale(0.92f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .size(w, h)
                .onGloballyPositioned { c ->
                    val pos = c.positionInRoot()
                    center[0] = pos.x + c.size.width / 2f
                    center[1] = pos.y + c.size.height / 2f
                },
        ) {
            val t = time.value
            val r = size.height / 2f
            // Track: warm sand by day, deep lagoon by night.
            drawRoundRect(lerp(DayTrack, NightTrack, p), cornerRadius = CornerRadius(r))
            drawRoundRect(lerp(DayTrackEdge, NightTrackEdge, p), cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
            // Night: three small twinkling stars on the side the sun left.
            if (p > 0.01f) {
                listOf(Offset(0.22f, 0.32f), Offset(0.36f, 0.62f), Offset(0.15f, 0.7f)).forEachIndexed { i, o ->
                    val tw = 0.55f + 0.45f * sin(t * 2.2f + i * 1.9f)
                    drawCircle(MoonFace.copy(alpha = p * tw), radius = 1.3.dp.toPx() * (if (i == 0) 1.2f else 0.9f), center = Offset(o.x * size.width, o.y * size.height))
                }
            }
            // Thumb slides across and turns from sun into a crescent moon.
            val inset = 3.dp.toPx()
            val tr = r - inset
            val cx = inset + tr + (size.width - 2 * (inset + tr)) * p
            val c = Offset(cx, r)
            val face = lerp(SunGold, MoonFace, p)
            // Sun rays fade out as it becomes the moon.
            if (p < 0.99f) {
                val spin = t * 0.6f
                repeat(8) { k ->
                    val a = spin + k * (PI.toFloat() / 4f)
                    val r1 = tr * 0.78f
                    val r2 = tr * 1.0f
                    drawLine(
                        SunGold.copy(alpha = (1f - p) * 0.9f),
                        Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), Offset(c.x + cos(a) * r2, c.y + sin(a) * r2),
                        1.4.dp.toPx(), StrokeCap.Round,
                    )
                }
            }
            drawCircle(face, radius = tr * (0.62f + 0.38f * p), center = c)
            // The bite that makes the crescent, in the track's colour.
            if (p > 0.01f) {
                drawCircle(
                    lerp(DayTrack, NightTrack, p),
                    radius = tr * 0.78f * p,
                    center = Offset(c.x - tr * 0.42f, c.y - tr * 0.3f),
                )
            }
        }
    }
}
