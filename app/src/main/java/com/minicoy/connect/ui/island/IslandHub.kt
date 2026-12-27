package com.minicoy.connect.ui.island

import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import com.minicoy.connect.ui.motion.TapFx
import com.minicoy.connect.ui.motion.rememberIdleTime
import com.minicoy.connect.ui.motion.rememberTapFx
import com.minicoy.connect.ui.motion.tapFxContent
import com.minicoy.connect.ui.motion.tapFxScene
import com.minicoy.connect.ui.theme.SunGold
import com.minicoy.connect.ui.three.Thing
import com.minicoy.connect.ui.three.ThingPicture
import androidx.compose.material.icons.rounded.Sos
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.IslandRepository
import com.minicoy.connect.data.PrayerCalculator
import com.minicoy.connect.data.PrayerSettingsStore
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.components.timeAgo
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.theme.adaptive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class IslandHubViewModel(private val repo: IslandRepository) : ViewModel() {
    data class State(val lastShip: String? = null, val openPolls: Int = 0, val donors: Int = 0)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            runCatching { repo.shipUpdates(1).firstOrNull() }.getOrNull()?.let { s -> _state.update { it.copy(lastShip = s.postedAt) } }
            runCatching { repo.polls().count { !it.ended } }.getOrNull()?.let { n -> _state.update { it.copy(openPolls = n) } }
            runCatching { repo.donors().size }.getOrNull()?.let { n -> _state.update { it.copy(donors = n) } }
        }
    }
}

/** The next prayer and how long until then: "Asr 3:55 PM", "in 1 h 20 m". */
data class NextPrayer(val at: String, val wait: String)

/** "Asr 3:55 PM · in 1 h 20 m", refreshed every 30 s. */
@Composable
fun rememberNextPrayer(store: PrayerSettingsStore): String = rememberNextPrayerParts(store)?.let { "${it.at} · ${it.wait}" } ?: ""

@Composable
fun rememberNextPrayerParts(store: PrayerSettingsStore): NextPrayer? {
    val settings by store.settings.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf<NextPrayer?>(null) }
    LaunchedEffect(settings) {
        while (true) {
            val now = LocalDateTime.now(PrayerCalculator.ZONE)
            val (p, at) = store.next(now)
            val left = Duration.between(now, at)
            val inText = if (left.toHours() > 0) "in\u00A0${left.toHours()}\u00A0h\u00A0${left.toMinutes() % 60}\u00A0m" else "in\u00A0${left.toMinutes().coerceAtLeast(1)}\u00A0min"
            text = NextPrayer("${p.label} ${at.format(DateTimeFormatter.ofPattern("h:mm'\u00A0'a"))}", inText)
            delay(30_000)
        }
    }
    return text
}

/** One quiet line on Home, under the weather: the next prayer. Opens today's times. */
@Composable
fun NextPrayerLine(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val next = rememberNextPrayerParts(appContainer().prayerSettings)
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClickLabel = "Prayer times", onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.NightsStay, null, tint = Color(0xFF7A5AC8).adaptive(), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(next?.let { "Next: ${it.at}" } ?: "Prayer times", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(next?.wait.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Four tiles at the top of the Island tab. */
@Composable
fun IslandHub(onShips: () -> Unit, onPrayer: () -> Unit, onPolls: () -> Unit, onDonors: () -> Unit, onLostFound: () -> Unit = {}, onNumbers: () -> Unit = {}) {
    val container = appContainer()
    val vm: IslandHubViewModel = viewModel { IslandHubViewModel(container.islandRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val next = rememberNextPrayer(container.prayerSettings)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Tile(Icons.Rounded.Sos, Thing.Lighthouse, "Emergency & numbers", "Hospital, police, auto stands and more. Tap to call.", EmergencyRed, onNumbers, Modifier.fillMaxWidth(), wide = true)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Rounded.DirectionsBoat, Thing.Boat, "Ships", s.lastShip?.let { "Updated ${timeAgo(it)}" } ?: "Minicoy sailings", Color(0xFF2D6FB3), onShips, Modifier.weight(1f))
            Tile(Icons.Rounded.NightsStay, null, "Prayer times", next.ifEmpty { "Today in Minicoy" }, Color(0xFF7A5AC8), onPrayer, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Rounded.HowToVote, Thing.Ballot, "Polls", if (s.openPolls > 0) "${s.openPolls} open" else "Ask the island", Color(0xFFD08A1E), onPolls, Modifier.weight(1f))
            Tile(Icons.Rounded.Bloodtype, Thing.Drop, "Blood donors", if (s.donors > 0) "${s.donors} donors" else "Join the list", Color(0xFFD0453F), onDonors, Modifier.weight(1f))
        }
        Tile(Icons.Rounded.TravelExplore, Thing.Chest, "Lost & found", "Lost something? Found something? Post it here.", Color(0xFF2E9E5B), onLostFound, Modifier.fillMaxWidth(), wide = true)
    }
}

/** The tiles without live data, for the screen pictures in src/shots. */
@Composable
internal fun IslandTilesPreview() = Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile(Icons.Rounded.DirectionsBoat, Thing.Boat, "Ships", "Updated 2h", Color(0xFF2D6FB3), {}, Modifier.weight(1f))
        Tile(Icons.Rounded.NightsStay, null, "Prayer times", "Asr 3:56 pm · in 1 h 42 m", Color(0xFF7A5AC8), {}, Modifier.weight(1f))
    }
    Tile(Icons.Rounded.TravelExplore, Thing.Chest, "Lost & found", "Lost something? Found something? Post it here.", Color(0xFF2E9E5B), {}, Modifier.fillMaxWidth(), wide = true)
}

/** A tile with its 3D object standing out over the top edge. Tapping sends the object hopping. */
@Composable
private fun Tile(icon: ImageVector, thing: Thing?, title: String, subtitle: String, tone: Color, onClick: () -> Unit, modifier: Modifier, wide: Boolean = false) {
    val c = tone.adaptive()
    val tap = rememberTapFx(TapFx.Splash)
    if (wide) {
        Row(
            modifier.padding(top = 8.dp).pressScale(0.96f).tapFxScene(tap, c).islandCard(elevation = 10.dp).background(MaterialTheme.colorScheme.surface)
                .background(Brush.linearGradient(listOf(c.copy(alpha = 0.18f), Color.Transparent))).clickable { tap.fire(); onClick() }.padding(start = 10.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(78.dp).tapFxContent(tap), contentAlignment = Alignment.Center) { if (thing != null) ThingPicture(thing, tone, Modifier.size(78.dp)) { TileIcon(icon, c) } else TileIcon(icon, c) }
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }
    Box(modifier.pressScale(0.95f).tapFxScene(tap, c)) {
        Column(
            Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 126.dp).islandCard(elevation = 10.dp)
                .background(MaterialTheme.colorScheme.surface)
                .background(Brush.linearGradient(listOf(Color.Transparent, c.copy(alpha = 0.16f))))
                .clickable { tap.fire(); onClick() }.padding(start = 16.dp, end = 16.dp, top = 62.dp, bottom = 16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.padding(start = 6.dp).size(76.dp).tapFxContent(tap), contentAlignment = Alignment.Center) {
            if (thing != null) ThingPicture(thing, tone, Modifier.size(76.dp)) { TileIcon(icon, c) }
            else MoonDial(Modifier.size(58.dp), c)
        }
    }
}

@Composable
private fun TileIcon(icon: ImageVector, c: Color) {
    Box(Modifier.padding(16.dp).size(44.dp).clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = c) }
}

/** Prayer times: a crescent hanging over a small dome, with a star that twinkles. */
@Composable
private fun MoonDial(modifier: Modifier, c: Color) {
    val time = rememberIdleTime()
    Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.26f), Color.Transparent), center, r * 1.1f), r * 1.1f)
        val sway = kotlin.math.sin(time.value * 1.2f) * 5f
        rotate(sway - 18f, center) {
            val moon = Path().apply { addOval(Rect(center, r * 0.62f)) }
            val bite = Path().apply { addOval(Rect(center + Offset(r * 0.30f, -r * 0.16f), r * 0.52f)) }
            drawPath(Path.combine(PathOperation.Difference, moon, bite), Brush.linearGradient(listOf(Color(0xFFFFE9A8), SunGold)))
        }
        val tw = 0.7f + 0.3f * kotlin.math.sin(time.value * 3.1f)
        val s = center + Offset(r * 0.34f, -r * 0.24f)
        repeat(2) { k -> rotate(k * 45f, s) { drawLine(Color(0xFFFFF3CC), s - Offset(r * 0.17f * tw, 0f), s + Offset(r * 0.17f * tw, 0f), r * 0.05f, StrokeCap.Round); drawLine(Color(0xFFFFF3CC), s - Offset(0f, r * 0.17f * tw), s + Offset(0f, r * 0.17f * tw), r * 0.05f, StrokeCap.Round) } }
    }
}
