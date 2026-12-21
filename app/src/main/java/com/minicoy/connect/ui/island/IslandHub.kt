package com.minicoy.connect.ui.island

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

/** "Next prayer · Asr at 3:55 pm (in 1 h 20 m)", refreshed every 30 s. */
@Composable
fun rememberNextPrayer(store: PrayerSettingsStore): String {
    val settings by store.settings.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    LaunchedEffect(settings) {
        while (true) {
            val now = LocalDateTime.now(PrayerCalculator.ZONE)
            val (p, at) = store.next(now)
            val left = Duration.between(now, at)
            val inText = if (left.toHours() > 0) "in ${left.toHours()} h ${left.toMinutes() % 60} m" else "in ${left.toMinutes().coerceAtLeast(1)} min"
            text = "${p.label} ${at.format(DateTimeFormatter.ofPattern("h:mm a"))} · $inText"
            delay(30_000)
        }
    }
    return text
}

/** Four tiles at the top of the Island tab. */
@Composable
fun IslandHub(onShips: () -> Unit, onPrayer: () -> Unit, onPolls: () -> Unit, onDonors: () -> Unit, onLostFound: () -> Unit = {}, onNumbers: () -> Unit = {}) {
    val container = appContainer()
    val vm: IslandHubViewModel = viewModel { IslandHubViewModel(container.islandRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val next = rememberNextPrayer(container.prayerSettings)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile(Icons.Rounded.Sos, "Emergency & numbers", "Hospital, police, auto stands and more. Tap to call.", EmergencyRed, onNumbers, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Rounded.DirectionsBoat, "Ships", s.lastShip?.let { "Updated ${timeAgo(it)}" } ?: "Minicoy sailings", Color(0xFF2D6FB3), onShips, Modifier.weight(1f))
            Tile(Icons.Rounded.NightsStay, "Prayer times", next.ifEmpty { "Today in Minicoy" }, Color(0xFF7A5AC8), onPrayer, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Rounded.HowToVote, "Polls", if (s.openPolls > 0) "${s.openPolls} open" else "Ask the island", Color(0xFFD08A1E), onPolls, Modifier.weight(1f))
            Tile(Icons.Rounded.Bloodtype, "Blood donors", if (s.donors > 0) "${s.donors} donors" else "Join the list", Color(0xFFD0453F), onDonors, Modifier.weight(1f))
        }
        Tile(Icons.Rounded.TravelExplore, "Lost & found", "Lost something? Found something? Post it here.", Color(0xFF2E9E5B), onLostFound, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Tile(icon: ImageVector, title: String, subtitle: String, tone: Color, onClick: () -> Unit, modifier: Modifier) {
    val c = tone.adaptive()
    Column(
        modifier.heightIn(min = 112.dp).pressScale(0.96f).islandCard(elevation = 8.dp)
            .background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick).padding(16.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c)
        }
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
