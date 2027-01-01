package com.minicoy.connect.ui.feed

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.minicoy.connect.ui.three.Thing
import com.minicoy.connect.ui.three.ThingPicture
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.SetMeal
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PushPin
import com.minicoy.connect.ui.components.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.ModalBottomSheet
import com.minicoy.connect.ui.components.OutlinedButton
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.AnnouncementRepository
import com.minicoy.connect.data.ProfileRepository
import com.minicoy.connect.data.Villages
import com.minicoy.connect.data.model.Announcement
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.components.timeAgo
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.news.CategoryBadge
import com.minicoy.connect.ui.news.NewsCategory
import com.minicoy.connect.ui.news.SourceBadge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Latest notices for the top of the home feed. */
class HomeExtrasViewModel(
    private val news: AnnouncementRepository,
    private val profiles: ProfileRepository,
) : ViewModel() {
    data class State(
        val notices: List<Announcement> = emptyList(),
        val birthdays: List<com.minicoy.connect.data.model.BirthdayPerson> = emptyList(),
        val wishes: List<com.minicoy.connect.data.model.BirthdayWish> = emptyList(),
        val message: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        refresh()
        // A notice posted, edited or removed on the News tab shows here at once.
        viewModelScope.launch { news.changes.collect { loadNews() } }
    }

    fun refresh() {
        loadNews()
        loadBirthdays()
    }

    private fun loadNews() {
        viewModelScope.launch {
            runCatching { news.latest(8) }.onSuccess { list ->
                _state.update { it.copy(notices = list.sortedByDescending { n -> n.pinned }) }
            }
        }
    }

    private fun loadBirthdays() {
        viewModelScope.launch {
            runCatching { profiles.birthdaysToday() }.onSuccess { b -> _state.update { it.copy(birthdays = b) } }
            if (_state.value.birthdays.any { it.isMe }) runCatching { profiles.myBirthdayWishes() }.onSuccess { w -> _state.update { it.copy(wishes = w) } }
        }
    }

    fun wish(p: com.minicoy.connect.data.model.BirthdayPerson) {
        // Show it straight away; put it back if the server says no.
        _state.update { s -> s.copy(birthdays = s.birthdays.map { if (it.id == p.id) it.copy(wishedByMe = true, wishes = it.wishes + 1) else it }) }
        viewModelScope.launch {
            try { profiles.wishBirthday(p.id); _state.update { it.copy(message = "You wished ${p.fullName.substringBefore(' ')} a happy birthday") } }
            catch (e: Exception) {
                _state.update { s -> s.copy(birthdays = s.birthdays.map { if (it.id == p.id) p else it }, message = e.toUserMessage()) }
            }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

// ---------------------------------------------------------------------------------- latest news

@Composable
fun LatestNewsStrip(notices: List<Announcement>, onOpen: (String) -> Unit, onSeeAll: () -> Unit) {
    if (notices.isEmpty()) return
    Column {
        StripHeader("Latest on the island", "All news", onSeeAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(notices, key = { it.id }) { n -> NoticeMiniCard(n) { onOpen(n.id) } }
        }
    }
}

@Composable
private fun NoticeMiniCard(n: Announcement, onClick: () -> Unit) {
    val cat = NewsCategory.of(n.category)
    Column(
        Modifier.width(240.dp).pressScale(0.96f).islandCard(elevation = 8.dp)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CategoryBadge(cat)
            if (n.pinned) Icon(Icons.Rounded.PushPin, "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        }
        Text(n.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.heightIn(min = 48.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SourceBadge(n.official)
            Spacer(Modifier.weight(1f))
            Text(timeAgo(n.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StripHeader(title: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action.isNotEmpty()) TextButton(onClick = onAction) { Text(action) } else Spacer(Modifier.height(48.dp))
    }
}

// ---------------------------------------------------------------------------------- village picker

/** One tidy button instead of a long sideways strip; the sheet shows every village at once. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VillagePickerButton(selected: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Posts", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Row(
            Modifier.clip(CircleShape)
                .background(if (selected != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClickLabel = "Choose village") { open = true }
                .heightIn(min = 40.dp)
                .padding(start = 14.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val fg = if (selected != null) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            Icon(Icons.Rounded.Place, null, tint = fg, modifier = Modifier.size(16.dp))
            Text(selected ?: "All villages", style = MaterialTheme.typography.labelLarge, color = fg)
            Icon(Icons.Rounded.ExpandMore, null, tint = fg, modifier = Modifier.size(18.dp))
        }
        AnimatedVisibility(selected != null, exit = fadeOut() + shrinkHorizontally()) {
            IconButton(onClick = { onSelect(null) }) { Icon(Icons.Rounded.Close, "Show all villages") }
        }
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            Text("Show posts from", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf<String?>(null) + Villages.all).forEach { v ->
                    val on = v == selected
                    Box(
                        Modifier.heightIn(min = 44.dp).clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { open = false; onSelect(v) }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            v ?: "All villages", style = MaterialTheme.typography.labelLarge,
                            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}


// ---------------------------------------------------------------------------------- create

/** The ＋ in the Home header: one sheet for everything you can make. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateButton(onPost: () -> Unit, onNews: () -> Unit, onOther: (String) -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    com.minicoy.connect.ui.components.FilledIconButton(
        onClick = { open = true },
        modifier = Modifier.padding(start = 4.dp).size(44.dp),
    ) { Icon(Icons.Rounded.Add, "Create") }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Text("Create", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp, bottom = 12.dp))
            CreateRow(Thing.Shell, 0, "Post", "A photo or update for everyone") { open = false; onPost() }
            CreateRow(Thing.Lighthouse, 1, "Share news", "An event, notice or ship time") { open = false; onNews() }
            CreateRow(Thing.Shop, 2, "Sell something", "Fish, boats, bikes, phones…") { open = false; onOther("sell") }
            CreateRow(Thing.Fish, 3, "Today's catch", "Fish type, how much, price per kg") { open = false; onOther("catch") }
            CreateRow(Thing.Chest, 4, "Lost or found", "With a photo and where") { open = false; onOther("lost") }
            CreateRow(Thing.Ballot, 5, "Poll", "Ask the island a question") { open = false; onOther("poll") }
            CreateRow(Thing.Letter, 6, "Job or service", "Hiring, or offering your skills") { open = false; onOther("hiring") }
        }
    }
}

/** One thing to make. The rows are dealt out from the right as the sheet comes up. */
@Composable
private fun CreateRow(thing: Thing, index: Int, title: String, body: String, onClick: () -> Unit) {
    val out = remember { androidx.compose.animation.core.Animatable(0f) }
    val still = com.minicoy.connect.ui.motion.rememberReduceMotion()
    val tap = com.minicoy.connect.ui.motion.rememberTapFx(com.minicoy.connect.ui.motion.TapFx.Confetti)
    LaunchedEffect(Unit) {
        if (still) out.snapTo(1f)
        else { kotlinx.coroutines.delay(90L + index * 55L); out.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 260f)) }
    }
    val tones = listOf(0xFF1FA9B8, 0xFFEE6A4D, 0xFF7A5AC8, 0xFFFFC145, 0xFF2E9E5B, 0xFFD08A1E, 0xFF2D6FB3)
    val tone = Color(tones[index % tones.size])
    Row(
        Modifier.graphicsLayer { val q = out.value; translationX = (1f - q) * 180.dp.toPx(); rotationZ = (1f - q) * 7f; alpha = (q * 1.4f).coerceIn(0f, 1f) }
            .fillMaxWidth().pressScale(0.97f).clip(RoundedCornerShape(22.dp)).clickable { tap.fire(); onClick() }.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(62.dp).clip(RoundedCornerShape(20.dp)).background(tone.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { ThingPicture(thing, tone, Modifier.size(54.dp)) }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


// ---------------------------------------------------------------------------------- birthdays

/** "Birthdays today": wish people one tap; on my own birthday, a celebration card with my wishes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthdaysStrip(
    people: List<com.minicoy.connect.data.model.BirthdayPerson>,
    wishes: List<com.minicoy.connect.data.model.BirthdayWish>,
    onWish: (com.minicoy.connect.data.model.BirthdayPerson) -> Unit,
    onOpen: (String) -> Unit,
) {
    if (people.isEmpty()) return
    var showWishes by remember { mutableStateOf(false) }
    Column {
        StripHeader("Birthdays today", "", {})
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(people, key = { it.id }) { p ->
                val vt = com.minicoy.connect.ui.theme.VillageThemes.of(p.village)
                Column(
                    Modifier.width(180.dp).pressScale(0.97f).islandCard(elevation = 8.dp)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { if (p.isMe) showWishes = true else onOpen(p.id) },
                ) {
                    Box(Modifier.fillMaxWidth().height(64.dp)) {
                        if (vt != null) com.minicoy.connect.ui.theme.VillageBackdrop(vt, Modifier.fillMaxWidth().height(64.dp), emblemSize = 56.dp, minis = false)
                        else Box(Modifier.fillMaxWidth().height(64.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)))
                        Icon(androidx.compose.material.icons.Icons.Rounded.Cake, null, tint = if (vt?.flagSymbol != null) vt.onGradient else Color.White, modifier = Modifier.align(Alignment.Center).size(30.dp))
                    }
                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(p.avatarUrl, p.fullName, 48.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(if (p.isMe) "Happy birthday, ${p.fullName.substringBefore(' ')}!" else p.fullName,
                            style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        Text(if (p.wishes > 0) "${p.wishes} wish${if (p.wishes == 1) "" else "es"}" else (p.village ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        when {
                            p.isMe -> OutlinedButton(onClick = { showWishes = true }, shape = RoundedCornerShape(18.dp)) { Text("See wishes") }
                            p.wishedByMe -> OutlinedButton(onClick = {}, enabled = false, shape = RoundedCornerShape(18.dp)) { Text("Wished") }
                            else -> Button(onClick = { onWish(p) }, shape = RoundedCornerShape(18.dp)) { Icon(androidx.compose.material.icons.Icons.Rounded.Celebration, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Wish") }
                        }
                    }
                }
            }
        }
    }
    if (showWishes) ModalBottomSheet(onDismissRequest = { showWishes = false }) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Your birthday wishes", style = MaterialTheme.typography.titleLarge)
            if (wishes.isEmpty()) Text("No wishes yet today. They'll show here as they arrive.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            wishes.forEach { w ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { showWishes = false; onOpen(w.fromId) }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(w.avatarUrl, w.fullName, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(w.fullName, style = MaterialTheme.typography.titleSmall)
                        Text("wished you a happy birthday" + (w.username?.let { " · @$it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
