package com.minicoy.connect.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.motion.AnimatedIcon
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.motion.rememberIdleTime
import com.minicoy.connect.ui.motion.rememberReduceMotion
import com.minicoy.connect.ui.motion.riseIn

/**
 * Living illustration for empty and first-run states: the icon keeps its own idle motion while
 * soft rings ripple out from the badge, like a pebble dropped in the lagoon.
 */
@Composable
fun EmptyIllustration(icon: ImageVector, motion: IconMotion, accent: Color = MaterialTheme.colorScheme.primary, size: Int = 96) {
    val time = rememberIdleTime()
    val reduce = rememberReduceMotion()
    Box(
        Modifier.size((size + 64).dp).drawBehind {
            val c = center
            val base = size.dp.toPx() / 2f
            if (!reduce) repeat(2) { k ->
                val p = ((time.value * 0.32f + k * 0.5f) % 1f)
                drawCircle(accent.copy(alpha = 0.16f * (1f - p)), radius = base + 32.dp.toPx() * p, center = c, style = Stroke(1.5.dp.toPx()))
            }
            drawCircle(accent.copy(alpha = 0.08f), radius = base + 12.dp.toPx(), center = c)
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size.dp).background(accent.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedIcon(icon, motion, accent, Modifier.size((size * 0.42f).dp), intensity = 1.2f)
        }
    }
}

/** Screen header + friendly empty state with an optional call to action, on the 8-point grid. */
@Composable
fun TabScaffold(
    title: String,
    icon: ImageVector,
    emptyTitle: String,
    emptyBody: String,
    ctaLabel: String? = null,
    onCta: () -> Unit = {},
    motion: IconMotion = IconMotion.Breathe,
    accent: Color = MaterialTheme.colorScheme.primary,
    footer: @Composable () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        if (title.isNotBlank()) {
            Spacer(Modifier.height(24.dp))
            Text(title, style = MaterialTheme.typography.headlineLarge)
        }
        Column(
            // Scrolls if a short landscape screen or large text doesn't leave room.
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.riseIn(0)) { EmptyIllustration(icon, motion, accent) }
            Spacer(Modifier.height(16.dp))
            Text(emptyTitle, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.riseIn(90))
            Spacer(Modifier.height(8.dp))
            Text(
                emptyBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp).riseIn(160),
            )
            if (ctaLabel != null) {
                Spacer(Modifier.height(32.dp))
                Button(
                    onClick = onCta,
                    modifier = Modifier.heightIn(min = 48.dp).riseIn(230).pressScale(0.95f),
                    shape = CircleShape,
                ) {
                    Text(ctaLabel, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            footer()
        }
    }
}


/**
 * The one "nothing here yet" look for lists: living icon, title, a line of help and an optional
 * button. Every list in the app uses this, so empty screens look and behave the same.
 */
@Composable
fun EmptyState(
    title: String,
    body: String,
    icon: ImageVector = com.minicoy.connect.ui.motion.LineIcons.Home,
    motion: IconMotion = IconMotion.Breathe,
    ctaLabel: String? = null,
    onCta: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.riseIn(0)) { EmptyIllustration(icon, motion, size = 72) }
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.riseIn(90))
        Spacer(Modifier.height(8.dp))
        Text(
            body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 320.dp).riseIn(160),
        )
        if (ctaLabel != null) {
            Spacer(Modifier.height(24.dp))
            Button(onClick = onCta, modifier = Modifier.heightIn(min = 48.dp).riseIn(230).pressScale(0.95f), shape = CircleShape) {
                Text(ctaLabel, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}
