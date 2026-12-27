package com.minicoy.connect.ui.weather

import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.sea.islandPage
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.WeatherRepository
import com.minicoy.connect.data.WeatherSnapshot
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.Motion
import com.minicoy.connect.ui.motion.RiseText
import com.minicoy.connect.ui.motion.cardIn
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.motion.riseIn
import com.minicoy.connect.ui.theme.OceanNavy
import com.minicoy.connect.ui.theme.PlusJakarta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------- state

data class WeatherUi(val snapshot: WeatherSnapshot? = null, val loading: Boolean = false, val error: String? = null)

class WeatherViewModel(private val repo: WeatherRepository) : ViewModel() {
    private val _state = MutableStateFlow(WeatherUi(repo.snapshot.value))
    val state: StateFlow<WeatherUi> = _state.asStateFlow()

    init {
        viewModelScope.launch { repo.snapshot.collect { s -> _state.update { it.copy(snapshot = s) } } }
        refresh()
    }

    fun refresh(force: Boolean = false) {
        if (_state.value.loading) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                repo.refresh(force)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = "Can't reach the weather service right now.") }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }
}

// ---------------------------------------------------------------------------- helpers

private val Ink = Color.White
private fun weatherText(size: TextUnit, weight: FontWeight = FontWeight.Normal, line: TextUnit = size * 1.3f, spacing: TextUnit = 0.sp) =
    TextStyle(fontFamily = PlusJakarta, fontWeight = weight, fontSize = size, lineHeight = line, letterSpacing = spacing,
        shadow = androidx.compose.ui.graphics.Shadow(Color(0x660A2A55), Offset(0f, 2f), 9f))

private val SkyShade = Color(0xFF0A2A55)

private fun deg(v: Double) = "${v.roundToInt()}°"
private fun hourLabel(iso: String) = runCatching {
    LocalDateTime.parse(iso).format(DateTimeFormatter.ofPattern("h a", Locale.ENGLISH))
}.getOrDefault("")
private fun clockLabel(iso: String) = runCatching {
    LocalDateTime.parse(iso).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
}.getOrDefault("--")
private fun todayLabel() = LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))
private fun compass(degrees: Int) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((degrees % 360) + 360 + 22) / 45) % 8]

private fun iconFor(code: Int, isDay: Boolean): ImageVector = when (skyFor(code)) {
    Sky.Clear -> if (isDay) LineIcons.Sun else LineIcons.Moon
    Sky.Partly -> if (isDay) LineIcons.CloudSun else LineIcons.CloudMoon
    Sky.Cloudy -> LineIcons.Cloud
    Sky.Fog -> LineIcons.Fog
    Sky.Drizzle, Sky.Rain, Sky.HeavyRain -> LineIcons.Rain
    Sky.Storm -> LineIcons.Storm
}

private fun iconTint(icon: ImageVector) = when (icon) {
    LineIcons.Sun, LineIcons.CloudSun -> Color(0xFFFFD66B)
    LineIcons.Moon, LineIcons.CloudMoon -> Color(0xFFC9D4FF)
    else -> Ink
}

/** Before the first reading: guess day or night from the clock. */
private fun fallbackDay() = LocalTime.now().hour in 6..17

/** Big thin temperature that counts up to its value (animateTemp in the card). */
@Composable
private fun AnimatedTemperature(value: Double?, size: TextUnit, modifier: Modifier = Modifier) {
    val target = value?.roundToInt()
    val anim = remember { Animatable(((target ?: 0) - 8).toFloat()) }
    LaunchedEffect(target) { if (target != null) anim.animateTo(target.toFloat(), tween(900, easing = Motion.EaseOutQuart)) }
    Row(modifier) {
        Text(
            if (target == null) "--" else anim.value.roundToInt().toString(),
            style = weatherText(size, FontWeight.ExtraLight, size * 0.95f, (-0.05f * size.value).sp),
            color = Ink,
        )
        Text("°", style = weatherText(size * 0.54f, FontWeight.ExtraLight, size * 0.6f), color = Ink, modifier = Modifier.padding(start = 2.dp))
    }
}

/** Frosted panel the rain splashes on. */
@Composable
private fun GlassPanel(day: Boolean, modifier: Modifier = Modifier, radius: Int = 24, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(radius.dp)
    Column(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = if (day) 0.14f else 0.07f))
            .border(1.dp, Color.White.copy(alpha = if (day) 0.2f else 0.1f), shape)
            .drawWithContent {
                drawContent()
                drawLine(Color.White.copy(alpha = if (day) 0.25f else 0.12f), Offset(radius.dp.toPx(), 0.5f), Offset(size.width - radius.dp.toPx(), 0.5f), 1.dp.toPx())
            },
    ) { content() }
}

@Composable
private fun Stat(icon: ImageVector, label: String, value: String, delay: Int, divider: Boolean, modifier: Modifier = Modifier, unit: String = "") {
    Column(
        modifier
            .drawBehind {
                if (divider) drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx())
            }
            .padding(horizontal = 7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Ink.copy(alpha = 0.72f), modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = weatherText(10.5.sp), color = Ink.copy(alpha = 0.72f), maxLines = 1)
        }
        // The unit is drawn smaller so values like "13 km/h" fit narrow phones without being cut off.
        Row(verticalAlignment = Alignment.Bottom) {
            RiseText(value, weatherText(16.sp, FontWeight.Medium), Ink, delayMillis = delay)
            if (unit.isNotEmpty()) Text(unit, style = weatherText(11.sp), color = Ink.copy(alpha = 0.8f), maxLines = 1, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
        }
    }
}

// ---------------------------------------------------------------------------- compact card (Feed)

/**
 * Live Minicoy weather at the top of the Feed. Tap for the full card, or drag the tab below it to
 * slide out the next hours and today's sea.
 */
@Composable
fun WeatherHero(vm: WeatherViewModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val s by vm.state.collectAsStateWithLifecycle()
    val drawer = com.minicoy.connect.ui.components.rememberDragOutState()
    val snap = s.snapshot
    Box(modifier) {
        if (snap != null && snap.hours.isNotEmpty()) androidx.compose.foundation.layout.Column(
            Modifier.padding(start = 30.dp, end = 30.dp, top = 214.dp).fillMaxWidth()
                .islandCard(RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp), 8.dp)
                .background(MaterialTheme.colorScheme.surface).padding(start = 12.dp, end = 12.dp, top = 32.dp),
        ) {
            com.minicoy.connect.ui.components.DragOut(drawer, openLabel = "Pull for the next hours", closeLabel = "Push back") { HoursDrawer(snap) }
        }
        SkyCard(vm, onOpen)
    }
}

@Composable
private fun HoursDrawer(snap: WeatherSnapshot) {
    val ink = MaterialTheme.colorScheme.onSurface; val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        snap.hours.take(6).forEachIndexed { i, h ->
            val icon = iconFor(h.code, h.isDay)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (i == 0) "Now" else hourLabel(h.time), style = MaterialTheme.typography.labelSmall, color = soft)
                Icon(icon, null, tint = if (iconTint(icon) == Ink) MaterialTheme.colorScheme.primary else com.minicoy.connect.ui.theme.SunGold, modifier = Modifier.size(22.dp))
                Text(deg(if (i == 0) snap.temp else h.temp), style = MaterialTheme.typography.titleSmall, color = ink)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(
            LineIcons.Thermo to ("Sea " + (snap.seaTemp?.let { deg(it) } ?: "--")),
            LineIcons.Sunrise to clockLabel(snap.sunrise),
            LineIcons.Sunset to clockLabel(snap.sunset),
        ).forEach { (icon, text) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(text, style = MaterialTheme.typography.labelMedium, color = ink, modifier = Modifier.padding(start = 5.dp))
            }
        }
    }
}

/** The sky itself. */
@Composable
private fun SkyCard(vm: WeatherViewModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snap = s.snapshot
    val day = snap?.isDay ?: fallbackDay()
    val sky = snap?.let { skyFor(it.code) } ?: Sky.Clear
    LaunchedEffect(Unit) { while (true) { delay(10 * 60_000L); vm.refresh() } }
    val shape = RoundedCornerShape(32.dp)
    val glow by animateColorAsState(skyGlow(sky, day), tween(1200), label = "glow")
    val cond = snap?.let { conditionLabel(it.code, it.isDay) } ?: if (s.error != null) "Weather unavailable" else "Checking the sky…"

    Box(
        modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(244.dp)
            .cardIn(120)
            .pressScale()
            .shadow(28.dp, shape, ambientColor = glow, spotColor = glow)
            .clip(shape)
            .semantics(mergeDescendants = true) {
                contentDescription = snap?.let { "Minicoy weather: ${deg(it.temp)}, $cond. Open details" } ?: cond
            }
            .clickable(role = Role.Button, onClick = onOpen),
    ) {
        SkyScene(sky, day, Modifier.fillMaxSize()) { surface ->
            // A soft shade behind the words, so they read on sun glow and white cloud alike.
            Box(Modifier.fillMaxSize().drawBehind {
                drawRect(Brush.verticalGradient(0f to SkyShade.copy(alpha = 0.42f), 0.30f to SkyShade.copy(alpha = 0.24f), 0.62f to Color.Transparent))
            })
            Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(LineIcons.Pin, null, tint = Ink, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Minicoy", style = weatherText(14.sp, FontWeight.Medium), color = Ink, modifier = Modifier.weight(1f))
                    Text(todayLabel(), style = weatherText(13.sp, FontWeight.Medium), color = Ink)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    AnimatedTemperature(snap?.temp, 64.sp)
                    Column(Modifier.padding(start = 12.dp)) {
                        RiseText(cond, weatherText(17.sp, FontWeight.Medium), Ink, delayMillis = 60)
                        snap?.let {
                            RiseText("H:${deg(it.hi)}  L:${deg(it.lo)}", weatherText(13.sp, FontWeight.Medium), Ink, delayMillis = 120)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                GlassPanel(day, surface.fillMaxWidth(), radius = 20) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 2.dp)) {
                        if (snap == null) {
                            Text(
                                if (s.error != null) "Tap to try again" else "Loading live weather…",
                                style = weatherText(13.sp), color = Ink.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        } else {
                            Stat(LineIcons.Drop, "Humidity", "${snap.humidity}%", 80, false, Modifier.weight(1.22f))
                            Stat(LineIcons.Wind, "Wind", "${snap.windKmh.roundToInt()}", 140, true, Modifier.weight(1f), unit = "km/h")
                            Stat(LineIcons.Waves, "Waves", snap.waveM?.let { "%.1f m".format(Locale.ENGLISH, it) } ?: "--", 200, true, Modifier.weight(1f))
                            Stat(LineIcons.Thermo, "Feels", deg(snap.feels), 260, true, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- full card

private enum class Facet(val label: String, val icon: ImageVector) { Air("Air", LineIcons.Thermo), Sea("Sea", LineIcons.Waves), Sun("Sun", LineIcons.Sun) }

/** The full animated weather card, live for Minicoy. */
@Composable
fun WeatherScreen(vm: WeatherViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snap = s.snapshot
    val day = snap?.isDay ?: fallbackDay()
    val sky = snap?.let { skyFor(it.code) } ?: Sky.Clear
    var facet by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(10 * 60_000L); vm.refresh() } }
    val glow by animateColorAsState(skyGlow(sky, day), tween(1200), label = "glow")
    val shape = RoundedCornerShape(40.dp)
    // Short, wide windows (landscape phones): reading on the left, the glass panel on the right.
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp && config.screenHeightDp < 600

    Box(
        Modifier.fillMaxSize().islandPage().drawBehind {
            // Ambient glow behind the card
            drawCircle(
                Brush.radialGradient(listOf(glow.copy(alpha = 0.35f), Color.Transparent), Offset(size.width / 2, size.height * 0.45f), size.maxDimension * 0.6f),
                size.maxDimension * 0.6f, Offset(size.width / 2, size.height * 0.45f),
            )
        },
    ) {
        Box(
            Modifier.fillMaxSize().padding(12.dp).cardIn()
                .shadow(40.dp, shape, ambientColor = OceanNavy, spotColor = OceanNavy)
                .clip(shape),
        ) {
            SkyScene(sky, day, Modifier.fillMaxSize()) { surface ->
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 24.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))
                                .clickable(onClickLabel = "Back", role = Role.Button, onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) { Icon(LineIcons.Back, "Back", tint = Ink, modifier = Modifier.size(20.dp)) }
                        Spacer(Modifier.width(10.dp))
                        Icon(LineIcons.Pin, null, tint = Ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Minicoy, Lakshadweep", style = weatherText(15.sp, FontWeight.Medium), color = Ink, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(todayLabel(), style = weatherText(13.sp), color = Ink.copy(alpha = 0.75f))
                    }
                    Column(Modifier.then(if (wide) Modifier.fillMaxWidth(0.45f) else Modifier).padding(horizontal = 24.dp, vertical = if (wide) 4.dp else 16.dp)) {
                        AnimatedTemperature(snap?.temp, if (wide) 72.sp else 104.sp)
                        RiseText(
                            snap?.let { conditionLabel(it.code, it.isDay) } ?: if (s.error != null) "Weather unavailable" else "Checking the sky…",
                            weatherText(20.sp, FontWeight.Medium), Ink, delayMillis = 60,
                        )
                        snap?.let { RiseText("H:${deg(it.hi)}  L:${deg(it.lo)}", weatherText(14.sp), Ink.copy(alpha = 0.78f), delayMillis = 120) }
                        Row(
                            Modifier.padding(top = 10.dp).clip(RoundedCornerShape(12.dp))
                                .clickable(onClickLabel = "Refresh weather") { vm.refresh(force = true) }
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(LineIcons.Refresh, null, tint = Ink.copy(alpha = 0.7f), modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    s.loading -> "Updating…"
                                    s.error != null && snap == null -> "Tap to try again"
                                    snap != null -> "Updated ${clockLabel(snap.time)}" + if (s.error != null) " · offline" else ""
                                    else -> ""
                                },
                                style = weatherText(12.sp), color = Ink.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
                if (snap != null) GlassPanel(day, surface.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).padding(12.dp).fillMaxWidth(if (wide) 0.55f else 1f), radius = 26) {
                    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 10.dp)) {
                        AnimatedContent(
                            targetState = facet,
                            transitionSpec = {
                                (fadeIn(tween(500, 80, Motion.EaseRise)) + slideInVertically(tween(500, 80, Motion.EaseRise)) { it / 3 }) togetherWith fadeOut(tween(150))
                            },
                            label = "facet",
                        ) { f ->
                            Row(Modifier.fillMaxWidth()) {
                                when (Facet.entries[f]) {
                                    Facet.Air -> {
                                        Stat(LineIcons.Drop, "Humidity", "${snap.humidity}%", 80, false, Modifier.weight(1f))
                                        Stat(LineIcons.Wind, "Wind", "${snap.windKmh.roundToInt()} km/h ${compass(snap.windDir)}", 140, true, Modifier.weight(1.3f))
                                        Stat(LineIcons.Thermo, "Feels like", deg(snap.feels), 200, true, Modifier.weight(1f))
                                    }
                                    Facet.Sea -> {
                                        Stat(LineIcons.Waves, "Waves", snap.waveM?.let { "%.1f m".format(Locale.ENGLISH, it) } ?: "--", 80, false, Modifier.weight(1f))
                                        Stat(LineIcons.Timer, "Period", snap.wavePeriod?.let { "${it.roundToInt()} s" } ?: "--", 140, true, Modifier.weight(1f))
                                        Stat(LineIcons.Thermo, "Sea", snap.seaTemp?.let { deg(it) } ?: "--", 200, true, Modifier.weight(1f))
                                    }
                                    Facet.Sun -> {
                                        Stat(LineIcons.Sunrise, "Sunrise", clockLabel(snap.sunrise), 80, false, Modifier.weight(1f))
                                        Stat(LineIcons.Sunset, "Sunset", clockLabel(snap.sunset), 140, true, Modifier.weight(1f))
                                        Stat(LineIcons.Sun, "UV max", snap.uvMax.roundToInt().toString(), 200, true, Modifier.weight(0.8f))
                                    }
                                }
                            }
                        }
                        Box(
                            Modifier.padding(horizontal = 4.dp, vertical = 14.dp).fillMaxWidth().height(1.dp)
                                .background(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent))),
                        )
                        key(snap.fetchedAt) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                snap.hours.forEachIndexed { i, h ->
                                    val icon = iconFor(h.code, h.isDay)
                                    Column(
                                        Modifier.weight(1f).riseIn(120 + i * 60)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (i == 0) Color.White.copy(alpha = if (day) 0.14f else 0.08f) else Color.Transparent)
                                            .padding(vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            if (i == 0) "Now" else hourLabel(h.time),
                                            style = weatherText(12.sp, if (i == 0) FontWeight.SemiBold else FontWeight.Normal),
                                            color = Ink.copy(alpha = if (i == 0) 1f else 0.75f), maxLines = 1,
                                        )
                                        Icon(icon, null, tint = iconTint(icon), modifier = Modifier.size(22.dp))
                                        Text(deg(if (i == 0) snap.temp else h.temp), style = weatherText(15.sp, FontWeight.Medium), color = Ink)
                                    }
                                }
                            }
                        }
                        FacetSwitch(facet, day) { facet = it }
                        Text(
                            "Weather data: Open-Meteo.com",
                            style = weatherText(10.sp), color = Ink.copy(alpha = 0.5f),
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The card's segmented control, with the sliding glass indicator. */
@Composable
private fun FacetSwitch(selected: Int, day: Boolean, onSelect: (Int) -> Unit) {
    BoxWithConstraints(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = if (day) 0.16f else 0.3f)).padding(4.dp),
    ) {
        val count = Facet.entries.size
        val itemW = maxWidth / count
        val x by animateDpAsState(itemW * selected, tween(550, easing = Motion.EaseSwap), label = "indicator")
        Box(
            Modifier.offset(x = x).width(itemW).height(52.dp).clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = if (day) 0.22f else 0.13f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
        )
        Row(Modifier.fillMaxWidth().height(52.dp)) {
            Facet.entries.forEachIndexed { i, f ->
                val on = i == selected
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                        .semantics { contentDescription = "${f.label} details" + if (on) ", selected" else "" }
                        .clickable(role = Role.Tab) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(f.icon, null, tint = Ink.copy(alpha = if (on) 1f else 0.6f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(f.label, style = weatherText(11.sp, FontWeight.Medium), color = Ink.copy(alpha = if (on) 1f else 0.6f))
                }
            }
        }
    }
}
