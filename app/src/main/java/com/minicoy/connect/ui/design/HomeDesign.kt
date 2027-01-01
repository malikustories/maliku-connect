package com.minicoy.connect.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.minicoy.connect.data.AppDesign
import com.minicoy.connect.data.Greeting
import com.minicoy.connect.data.HomePicture
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.motion.rememberSceneTime
import com.minicoy.connect.ui.openDownload
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/** The design in force: the last one fetched, or the one saved on this phone. */
@Composable
fun appDesign(): AppDesign { val d by appContainer().appConfig.design.collectAsStateWithLifecycle(); return d }

/** A heading the owner can reword from the server; [builtIn] is what the app says otherwise. */
@Composable
fun designWord(key: String, builtIn: String): String = appDesign().words[key] ?: builtIn

private fun today() = LocalDate.now(ZoneId.of("Asia/Kolkata"))

/** Everything above the posts on Home, in the order set on the server. Parts with nothing to show take no room. */
@Composable
fun HomeSections(design: AppDesign, part: @Composable (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        design.home.forEach { name ->
            key(name) {
                when (name) {
                    "greeting" -> design.greeting?.takeIf { it.shownOn(today()) }?.let { GreetingCard(it) }
                    "picture" -> design.picture?.takeIf { it.shownOn(today()) }?.let { PictureCard(it) }
                    else -> part(name)
                }
            }
        }
    }
}

@Composable
private fun GreetingCard(g: Greeting) {
    val base = Color(g.colour); val ink = if (base.luminance() > 0.42f) Color(0xFF10202B) else Color.White
    val time = rememberSceneTime()
    Box(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().islandCard(elevation = 8.dp)
            .background(Brush.linearGradient(listOf(base, lerp(base, if (ink == Color.White) Color.Black else Color.White, 0.28f)))),
    ) {
        Canvas(Modifier.matchParentSize()) { motif(g.motif, ink, time.value) }
        Text(g.text, style = MaterialTheme.typography.titleLarge, color = ink,
            modifier = Modifier.fillMaxWidth(if (g.motif == "plain") 1f else 0.74f).heightIn(min = 84.dp).padding(horizontal = 20.dp, vertical = 20.dp).align(Alignment.CenterStart))
    }
}

private fun DrawScope.motif(name: String, ink: Color, t: Float) {
    val c = Offset(size.width - size.height.coerceAtMost(110.dp.toPx()) * 0.62f, size.height / 2f); val r = 26.dp.toPx()
    fun star(at: Offset, s: Float, a: Float) {
        val p = Path(); for (i in 0 until 10) { val q = Math.PI * i / 5 - Math.PI / 2; val k = if (i % 2 == 0) s else s * 0.42f; val x = at.x + k * cos(q).toFloat(); val y = at.y + k * sin(q).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
        p.close(); drawPath(p, ink.copy(alpha = a))
    }
    fun twinkle(i: Int) = 0.35f + 0.45f * (0.5f + 0.5f * sin(t * 1.6f + i * 2.1f))
    when (name) {
        "moon" -> {
            val full = Path().apply { addOval(Rect(c, r)) }; val bite = Path().apply { addOval(Rect(c + Offset(r * 0.46f, -r * 0.20f), r * 0.84f)) }
            drawPath(Path().apply { op(full, bite, PathOperation.Difference) }, ink.copy(alpha = 0.95f))
            star(c + Offset(r * 0.62f, -r * 0.12f), r * 0.30f, 0.95f); star(c + Offset(-r * 1.5f, -r * 0.8f), r * 0.17f, twinkle(0)); star(c + Offset(r * 1.25f, r * 0.85f), r * 0.14f, twinkle(1)); star(c + Offset(-r * 1.25f, r * 0.9f), r * 0.12f, twinkle(2))
        }
        "stars" -> listOf(Triple(0f, 0f, 0.62f), Triple(-1.25f, -0.7f, 0.30f), Triple(1.15f, -0.75f, 0.26f), Triple(-1.0f, 0.95f, 0.24f), Triple(1.1f, 0.85f, 0.32f)).forEachIndexed { i, (x, y, s) -> star(c + Offset(r * x, r * y), r * s, if (i == 0) 0.95f else twinkle(i)) }
        "flag" -> {
            val w = r * 2.5f; val h = r * 0.52f; val left = c.x - w / 2; val top = c.y - h * 1.5f
            // Short strips, each a little lower than the last, so the cloth moves.
            repeat(24) { i -> val dx = w / 24; val sway = sin(t * 2.2f + i * 0.32f) * r * 0.09f
                listOf(Color(0xFFFF9933), Color.White, Color(0xFF138808)).forEachIndexed { k, col -> drawRect(col, Offset(left + i * dx, top + k * h + sway), Size(dx + 1f, h + 1f)) } }
// The wheel, with its twenty-four spokes.
            val navy = Color(0xFF000080); val hub = Offset(c.x, c.y + sin(t * 2.2f + 12 * 0.32f) * r * 0.09f); val rim = h * 0.42f
            drawCircle(navy, rim, hub, style = androidx.compose.ui.graphics.drawscope.Stroke(h * 0.06f)); drawCircle(navy, rim * 0.16f, hub)
            repeat(24) { i -> val a = Math.PI * i / 12; drawLine(navy, hub, hub + Offset((cos(a) * rim).toFloat(), (sin(a) * rim).toFloat()), h * 0.022f) }
        }
    }
}

@Composable
private fun PictureCard(p: HomePicture) {
    var failed by remember(p.url) { mutableStateOf(false) }
    // No signal and never loaded: a picture without words would only be an empty box.
    if (failed && p.title == null && p.text == null) return
    val context = LocalContext.current
    Box(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().islandCard(elevation = 8.dp).background(MaterialTheme.colorScheme.primaryContainer)
            .then(p.link?.let { link -> Modifier.clickable(onClickLabel = "Open") { openDownload(context, link) } } ?: Modifier),
    ) {
        if (failed) Box(Modifier.fillMaxWidth().heightIn(min = 96.dp))
        else AsyncImage(p.url, p.title ?: "Picture", contentScale = ContentScale.Crop, onError = { failed = true }, modifier = Modifier.fillMaxWidth().aspectRatio(2f))
        if (p.title != null || p.text != null) Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(if (failed) Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)) else Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                .padding(start = 20.dp, end = 20.dp, top = 36.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val ink = if (failed) MaterialTheme.colorScheme.onPrimaryContainer else Color.White
            p.title?.let { Text(it, style = MaterialTheme.typography.titleLarge, color = ink) }
            p.text?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.92f)) }
        }
    }
}
