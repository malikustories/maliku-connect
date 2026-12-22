package com.minicoy.connect.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.motion.AnimatedIcon
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.TapFx
import com.minicoy.connect.ui.motion.rememberIdleTime
import com.minicoy.connect.ui.motion.riseIn
import com.minicoy.connect.ui.theme.LocalVillageTheme
import com.minicoy.connect.ui.three.Thing
import com.minicoy.connect.ui.three.ThingStage
import kotlin.math.sin

/** The 3D object that goes with an icon's meaning, when a screen doesn't name one itself. */
private fun thingFor(motion: IconMotion): Thing = when (motion) {
    IconMotion.Settle -> Thing.Islet
    IconMotion.Megaphone, IconMotion.Flicker, IconMotion.Glint -> Thing.Lighthouse
    IconMotion.Awning, IconMotion.Steam -> Thing.Shop
    IconMotion.Bubble -> Thing.Chat
    IconMotion.Rock -> Thing.Boat
    IconMotion.Heartbeat -> Thing.Drop
    IconMotion.Sway -> Thing.Fish
    IconMotion.Confetti -> Thing.Heart
    IconMotion.Wiggle -> Thing.Chest
    else -> Thing.Shell
}

/**
 * Empty and first-run illustration: a 3D object floating over its shadow. It turns slowly by
 * itself, spins under a finger and hops when tapped. A phone without 3D shows the living icon.
 */
@Composable
fun EmptyIllustration(icon: ImageVector, motion: IconMotion, accent: Color = MaterialTheme.colorScheme.primary, size: Int = 96, thing: Thing? = null) {
    val time = rememberIdleTime()
    val tint = (LocalVillageTheme.current?.primary ?: accent).toArgb()
    val box = (size + 84).dp
    Box(
        Modifier.size(box).drawBehind {
            // The shadow breathes against the float of the object above it.
            val k = 0.86f + 0.14f * sin(time.value * 1.8f)
            val w = this.size.width * 0.52f * k
            drawOval(accent.copy(alpha = 0.16f), Offset(center.x - w / 2f, this.size.height * 0.90f), Size(w, this.size.height * 0.075f))
        },
        contentAlignment = Alignment.Center,
    ) {
        ThingStage(thing ?: thingFor(motion), tint, Modifier.fillMaxSize().padding(bottom = 8.dp)) {
            Box(Modifier.size(size.dp).align(Alignment.Center).background(accent.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
                AnimatedIcon(icon, motion, accent, Modifier.size((size * 0.42f).dp), intensity = 1.2f)
            }
        }
    }
}

@Composable
private fun Words(title: String, body: String, ctaLabel: String?, onCta: () -> Unit) {
    Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.riseIn(90))
    Spacer(Modifier.height(8.dp))
    Text(
        body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 320.dp).riseIn(160),
    )
    if (ctaLabel != null) {
        Spacer(Modifier.height(24.dp))
        Button(onClick = onCta, modifier = Modifier.heightIn(min = 52.dp).riseIn(230), fx = TapFx.forLabel(ctaLabel)) {
            Text(ctaLabel, modifier = Modifier.padding(horizontal = 12.dp))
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
    thing: Thing? = null,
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
            Box(Modifier.riseIn(0)) { EmptyIllustration(icon, motion, accent, thing = thing) }
            Spacer(Modifier.height(8.dp))
            Words(emptyTitle, emptyBody, ctaLabel, onCta)
            Spacer(Modifier.height(16.dp))
            footer()
        }
    }
}

/**
 * The one "nothing here yet" look for lists: a 3D object, title, a line of help and an optional
 * button. Every list in the app uses this, so empty screens look and behave the same.
 */
@Composable
fun EmptyState(
    title: String,
    body: String,
    icon: ImageVector = LineIcons.Home,
    motion: IconMotion = IconMotion.Breathe,
    ctaLabel: String? = null,
    onCta: () -> Unit = {},
    modifier: Modifier = Modifier,
    thing: Thing? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.riseIn(0)) { EmptyIllustration(icon, motion, size = 84, thing = thing) }
        Spacer(Modifier.height(8.dp))
        Words(title, body, ctaLabel, onCta)
    }
}
