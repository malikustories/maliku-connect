package com.minicoy.connect.ui.island

import androidx.compose.foundation.layout.fillMaxHeight
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import com.minicoy.connect.ui.components.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minicoy.connect.data.AsrRule
import com.minicoy.connect.data.Prayer
import com.minicoy.connect.data.PrayerCalculator
import com.minicoy.connect.data.PrayerMethod
import com.minicoy.connect.data.PrayerReminders
import com.minicoy.connect.data.ShipUpdate
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.EmptyState
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.IslandChip
import com.minicoy.connect.ui.components.OfflineBanner
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.components.timeAgo
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.social.SubScreen
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

// ====================================================================== ships

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShipsScreen(onBack: () -> Unit) {
    val container = appContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The last list seen shows at once, so sailings can be checked with no signal too.
    var updates by remember { mutableStateOf(container.offlineCache.read<List<ShipUpdate>>("ships")) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(0) }  // 0 all, 1 updates, 2 schedules
    fun load() = scope.launch {
        try {
            val fresh = container.islandRepository.shipUpdates(150)
            updates = fresh; error = null
            container.offlineCache.write("ships", fresh)
        } catch (e: Exception) { error = e.toUserMessage() }
        refreshing = false
    }
    LaunchedEffect(Unit) { load() }
    val openLink: (String) -> Unit = { link -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, link.toUri())) } }
    val open: (ShipUpdate) -> Unit = { u -> u.link?.let(openLink) }
    var photo by remember { mutableStateOf<com.minicoy.connect.data.ShipFile?>(null) }

    SubScreen("Ships", onBack) {
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refreshing = true; load() }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(12.dp))
                        Text(if (updates?.any { it.own } == true) "From LakShip (unofficial) and the Minicoy Connect team. Confirm times at the port." else "Source: LakShip (unofficial). Confirm times at the port.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val all = updates
                if (all != null && error != null) item { OfflineBanner(inset = 0.dp) }
                val latestSchedule = all?.firstOrNull { it.isSchedule }
                if (latestSchedule != null) item {
                    Row(
                        Modifier.fillMaxWidth().islandCard(elevation = 8.dp).background(MaterialTheme.colorScheme.surface).clickable { open(latestSchedule) }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Latest schedule PDF", style = MaterialTheme.typography.titleMedium)
                            Text(latestSchedule.docTitle ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            Text("Posted ${timeAgo(latestSchedule.postedAt)} · ${if (latestSchedule.own) "tap to open" else "opens in Telegram"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All", "Minicoy updates", "Schedules").forEachIndexed { i, l -> IslandChip(l, filter == i, { filter = i }) }
                    }
                }
                when {
                    all == null && error == null -> item { SkeletonCards(3, withAvatar = false) }
                    all == null -> item { ErrorBanner(error) }
                    else -> {
                        val shown = when (filter) { 1 -> all.filter { it.mentionsMinicoy }; 2 -> all.filter { it.isSchedule }; else -> all }
                        if (shown.isEmpty()) item { EmptyState("Nothing yet", "Posts about Minicoy from the last 30 days show here, checked every 10 minutes.", thing = com.minicoy.connect.ui.three.Thing.Boat, icon = LineIcons.Waves) }
                        items(shown, key = { it.id }) { u -> ShipCard(u, onLink = openLink, onPhoto = { photo = it }) }
                    }
                }
            }
        }
    }
    photo?.let { f -> com.minicoy.connect.ui.chat.ImageViewer(f.url, "", mediaUrl = { it }, onDismiss = { photo = null }) }
}

@Composable
private fun ShipCard(u: ShipUpdate, onLink: (String) -> Unit, onPhoto: (com.minicoy.connect.data.ShipFile) -> Unit) {
    val time = runCatching { OffsetDateTime.parse(u.postedAt).atZoneSameInstant(PrayerCalculator.ZONE).format(DateTimeFormatter.ofPattern("EEE d MMM, h:mm a")) }.getOrDefault("")
    Column(
        Modifier.fillMaxWidth().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Text(timeAgo(u.postedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (u.own) Text("Posted by the Minicoy Connect team", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        u.docTitle?.takeIf { !u.own }?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(it, style = MaterialTheme.typography.titleSmall)
            }
        }
        if (u.body.isNotBlank()) com.minicoy.connect.ui.components.DragOutText(
            // Telegram posts use long ------ rules that wrap into a stray "--" line on phones: shorten them.
            u.body.replace("*", "").replace(Regex("[-=_]{8,}"), "──────────"), if (u.own) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            lines = 8,
        )
        u.photos.forEach { f ->
            coil3.compose.AsyncImage(f.url, "Photo", contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClickLabel = "See the whole photo") { onPhoto(f) })
        }
        u.pdfs.forEach { f ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                    .clickable(onClickLabel = "Open PDF") { onLink(f.url) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(f.name.ifBlank { "Document" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        if (!u.own) TextButton(onClick = { u.link?.let(onLink) }, contentPadding = PaddingValues(0.dp)) { Text(if (u.docTitle != null) "Open PDF in Telegram" else "View on Telegram") }
    }
}

// ====================================================================== prayer times

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PrayerScreen(onBack: () -> Unit) {
    val container = appContainer()
    val store = container.prayerSettings
    val settings by store.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var day by remember { mutableStateOf(LocalDate.now(PrayerCalculator.ZONE)) }
    var sheet by remember { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(PrayerReminders.canNotify(context)) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> canNotify = ok }
    val times = remember(day, settings) { store.times(day) }
    val next = rememberNextPrayer(store)
    val nowPrayer = remember(settings) { store.next().first }

    fun toggle(p: Prayer) {
        if (Build.VERSION.SDK_INT >= 33 && !canNotify) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        store.update { s -> s.copy(reminders = if (p in s.reminders) s.reminders - p else s.reminders + p) }
        PrayerReminders.reschedule(context)
    }

    SubScreen("Prayer times", onBack, trailing = { IconButton(onClick = { sheet = true }) { Icon(Icons.Rounded.Tune, "Calculation settings") } }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(
                    Modifier.fillMaxWidth().islandCard(elevation = 8.dp).background(MaterialTheme.colorScheme.surface).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Next prayer", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(next, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { day = day.minusDays(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous day") }
                    Text(
                        if (day == LocalDate.now(PrayerCalculator.ZONE)) "Today, " + day.format(DateTimeFormatter.ofPattern("d MMM")) else day.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy")),
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    IconButton(onClick = { day = day.plusDays(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next day") }
                }
            }
            item { CalendarStrip(day, settings.hijriAdjust) }
            item {
                Column(Modifier.fillMaxWidth().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface)) {
                    Prayer.entries.forEachIndexed { i, p ->
                        val isNext = day == LocalDate.now(PrayerCalculator.ZONE) && p == nowPrayer
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 60.dp)
                                .background(if (isNext) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent)
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(p.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), color = if (p == Prayer.Sunrise) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            Text(times[p]!!.format(DateTimeFormatter.ofPattern("h:mm a")), style = MaterialTheme.typography.titleMedium, color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            IconButton(onClick = { toggle(p) }) {
                                val on = p in settings.reminders
                                Icon(if (on) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff, if (on) "Turn off ${p.label} reminder" else "Remind me at ${p.label}",
                                    tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (i < Prayer.entries.size - 1) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
            if (settings.reminders.isNotEmpty() && !canNotify) item { ErrorBanner("Notifications are off for Minicoy Connect, so reminders can't show. Turn them on in your phone's settings.") }
            if (settings.reminders.isNotEmpty() && !PrayerReminders.exactAllowed(context)) item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
                    Text("Reminders may arrive a few minutes late", style = MaterialTheme.typography.titleSmall)
                    Text("Allow \"Alarms & reminders\" for on-time reminders.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = {
                        if (Build.VERSION.SDK_INT >= 31) runCatching {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
                        }
                    }) { Text("Allow") }
                }
            }
            item {
                Text(
                    "Calculated on your phone for Minicoy (8.28° N, 73.05° E) using the ${settings.method.label} method, ${settings.asr.label} Asr. " +
                        "Your mosque may differ by a few minutes: adjust each prayer with the settings button at the top. Tap a bell for a reminder.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Calculation", style = MaterialTheme.typography.titleLarge)
            PrayerMethod.entries.forEach { m ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { store.update { it.copy(method = m) }; PrayerReminders.reschedule(context) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(settings.method == m, onClick = null); Spacer(Modifier.width(8.dp)); Text(m.label)
                }
            }
            Text("Asr", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AsrRule.entries.forEach { a -> IslandChip(a.label, settings.asr == a, { store.update { it.copy(asr = a) }; PrayerReminders.reschedule(context) }) }
            }
            Text("Remind me", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 5, 10, 15).forEach { m -> IslandChip(if (m == 0) "On time" else "$m min before", settings.minutesBefore == m, { store.update { it.copy(minutesBefore = m) }; PrayerReminders.reschedule(context) }) }
            }
            Text("Hijri date (match the local moon sighting)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(-2, -1, 0, 1, 2).forEach { a -> IslandChip(if (a > 0) "+$a day" else if (a == 0) "As calculated" else "$a day", settings.hijriAdjust == a, { store.update { it.copy(hijriAdjust = a) } }) }
            }
            Text("Match your mosque (minutes)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Prayer.entries.forEach { p ->
                val v = settings.adjust[p] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.label, modifier = Modifier.weight(1f))
                    TextButton(onClick = { store.update { it.copy(adjust = it.adjust + (p to (v - 1).coerceAtLeast(-30))) }; PrayerReminders.reschedule(context) }) { Text("−") }
                    Text(if (v > 0) "+$v" else "$v", modifier = Modifier.width(36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    TextButton(onClick = { store.update { it.copy(adjust = it.adjust + (p to (v + 1).coerceAtMost(30))) }; PrayerReminders.reschedule(context) }) { Text("+") }
                }
            }
        }
    }
}



// ====================================================================== Hijri + Nakaiy

/** Under the day picker: the Hijri date and the Nakaiy season, each opening its full calendar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarStrip(day: LocalDate, hijriAdjust: Int) {
    val hijri = remember(day, hijriAdjust) { com.minicoy.connect.data.HijriCalendar.of(day, hijriAdjust) }
    val nakaiy = remember(day) { com.minicoy.connect.data.NakaiyCalendar.on(day) }
    var sheet by remember { mutableStateOf<String?>(null) }
    // Both cards take the taller one's height, so the pair lines up.
    Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).fillMaxHeight().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).clickable { sheet = "hijri" }.padding(14.dp),
        ) {
            Text("Hijri", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${hijri.day} ${hijri.monthName}", style = MaterialTheme.typography.titleMedium)
            Text("${hijri.year} AH" + (com.minicoy.connect.data.HijriCalendar.occasion(hijri)?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 2)
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).clickable { sheet = "nakai" }.padding(14.dp),
        ) {
            Text("Nakaiy", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(nakaiy.name, style = MaterialTheme.typography.titleMedium)
            Text(nakaiy.characteristics, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
    if (sheet == "hijri") ModalBottomSheet(onDismissRequest = { sheet = null }) { HijriMonth(day, hijriAdjust) }
    if (sheet == "nakai") ModalBottomSheet(onDismissRequest = { sheet = null }) { NakaiyList(day) }
}

@Composable
private fun HijriMonth(start: LocalDate, adjust: Int) {
    var anchor by remember { mutableStateOf(start) }
    val days = remember(anchor, adjust) { com.minicoy.connect.data.HijriCalendar.monthDays(anchor, adjust) }
    val today = LocalDate.now(PrayerCalculator.ZONE)
    val first = days.first()
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { anchor = days.first().first.minusDays(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous month") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${first.second.monthName} ${first.second.year} AH", style = MaterialTheme.typography.titleLarge)
                Text("${first.first.format(DateTimeFormatter.ofPattern("d MMM"))} – ${days.last().first.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { anchor = days.last().first.plusDays(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next month") }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        val lead = first.first.dayOfWeek.value % 7
        val cells: List<Pair<LocalDate, com.minicoy.connect.data.HijriDate>?> = List(lead) { null } + days
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { cell ->
                    Box(Modifier.weight(1f).padding(2.dp).heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
                        if (cell != null) {
                            val (g, h) = cell
                            val isToday = g == today
                            val occasion = com.minicoy.connect.data.HijriCalendar.occasion(h) != null
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(when { isToday -> MaterialTheme.colorScheme.primary; occasion -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f); else -> androidx.compose.ui.graphics.Color.Transparent })
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("${h.day}", style = MaterialTheme.typography.titleMedium, color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                Text("${g.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        val marked = days.mapNotNull { (g, h) -> com.minicoy.connect.data.HijriCalendar.occasion(h)?.let { g to it } }
        if (marked.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            marked.forEach { (g, o) -> Text("${g.format(DateTimeFormatter.ofPattern("EEE d MMM"))} · $o", style = MaterialTheme.typography.bodyMedium) }
        }
        Spacer(Modifier.height(8.dp))
        Text("Umm al-Qura calculation. Eid and Ramadan follow the local moon sighting: adjust the date with the settings button if your mosque differs.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NakaiyList(day: LocalDate) {
    val current = remember(day) { com.minicoy.connect.data.NakaiyCalendar.on(day) }
    val fmt = DateTimeFormatter.ofPattern("MMM d")
    LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Text("Nakaiy calendar", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp))
            Text("27 seasons used for fishing and farming", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        }
        // Start the list at the current season so "now" is on top.
        val all = com.minicoy.connect.data.NakaiyCalendar.all
        val i = all.indexOf(current)
        val ordered = all.drop(i) + all.take(i)
        items(ordered, key = { it.name }) { n ->
            val now = n == current
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(if (now) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
                    .padding(14.dp),
            ) {
                Column(Modifier.width(96.dp)) {
                    Text(n.name, style = MaterialTheme.typography.titleSmall, color = if (now) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    Text("${java.time.LocalDate.of(2001, n.from.month, n.from.dayOfMonth).format(fmt)} – ${java.time.LocalDate.of(2001, n.to.month, n.to.dayOfMonth).format(fmt)}",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (now) Text("Now", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(12.dp))
                Text(n.characteristics, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}
