package com.minicoy.connect.ui.island

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.LocalTaxi
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Sos
import com.minicoy.connect.ui.components.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minicoy.connect.data.NumberCategories
import com.minicoy.connect.data.UsefulNumber
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.EmptyState
import com.minicoy.connect.ui.components.IslandChip
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.directory.dial
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.social.SubScreen
import com.minicoy.connect.ui.theme.adaptive
import kotlinx.coroutines.launch

private const val CACHE_KEY = "useful_numbers"
val EmergencyRed = Color(0xFFD0453F)

fun numberIcon(category: String): ImageVector = when (category) {
    "emergency" -> Icons.Rounded.Sos
    "health" -> Icons.Rounded.LocalHospital
    "police" -> Icons.Rounded.LocalPolice
    "auto" -> Icons.Rounded.LocalTaxi
    "utilities" -> Icons.Rounded.Bolt
    "travel" -> Icons.Rounded.DirectionsBoat
    else -> Icons.Rounded.Phone
}

fun numberTone(category: String): Color = when (category) {
    "emergency" -> EmergencyRed
    "health" -> Color(0xFF2E9E5B)
    "police" -> Color(0xFF2D6FB3)
    "auto" -> Color(0xFFD08A1E)
    "utilities" -> Color(0xFF7A5AC8)
    "travel" -> Color(0xFF1F8A99)
    else -> Color(0xFF6B7A86)
}

/**
 * Emergency & useful numbers. Shows the last saved copy straight away, so it still works
 * with no signal once it has been opened once, then refreshes from the server.
 */
@Composable
fun UsefulNumbersScreen(onBack: () -> Unit) {
    val container = appContainer()
    val repo = container.islandRepository
    val cache = container.offlineCache
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var numbers by remember { mutableStateOf(cache.read<List<UsefulNumber>>(CACHE_KEY)) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf<String?>(null) }

    fun load() = scope.launch {
        try {
            val fresh = repo.usefulNumbers()
            numbers = fresh; error = null
            cache.write(CACHE_KEY, fresh)
        } catch (e: Exception) {
            error = e.toUserMessage()
        }
        refreshing = false
    }
    LaunchedEffect(Unit) { load() }

    SubScreen("Emergency & numbers", onBack) {
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refreshing = true; load() }, modifier = Modifier.fillMaxSize()) {
            val all = numbers.orEmpty()
            val present = NumberCategories.all.filter { (key, _) -> all.any { it.category == key } }
            val shown = all.filter { category == null || it.category == category }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (error != null) item {
                    Text(
                        if (numbers != null) "Offline: showing the numbers saved on this phone." else error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (present.size > 1) item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { IslandChip("All", category == null, { category = null }) }
                        items(present, key = { it.first }) { (key, label) ->
                            IslandChip(label, category == key, { category = key }, icon = numberIcon(key), accent = numberTone(key).adaptive())
                        }
                    }
                }
                when {
                    numbers == null && error == null -> item {
                        Text("Loading numbers…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    numbers != null && all.isEmpty() -> item {
                        EmptyState("No numbers yet", "Island numbers will appear here soon.", thing = com.minicoy.connect.ui.three.Thing.Lighthouse)
                    }
                    else -> NumberCategories.all.forEach { (key, label) ->
                        val group = shown.filter { it.category == key }
                        if (group.isNotEmpty()) {
                            item(key = "h-$key") {
                                Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                            }
                            items(group, key = { it.id }) { n -> NumberRow(n) { dial(context, n.phone) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberRow(n: UsefulNumber, onCall: () -> Unit) {
    val tone = numberTone(n.category).adaptive()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).pressScale(0.98f).islandCard(elevation = 6.dp)
            .background(MaterialTheme.colorScheme.surface).clickable(onClick = onCall).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tone.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(numberIcon(n.category), null, tint = tone)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(n.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(n.phone, n.village).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            n.note?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            onClick = onCall,
            shape = CircleShape,
            modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = tone, contentColor = Color.White),
        ) { Icon(Icons.Rounded.Call, contentDescription = "Call ${n.name}") }
    }
}
