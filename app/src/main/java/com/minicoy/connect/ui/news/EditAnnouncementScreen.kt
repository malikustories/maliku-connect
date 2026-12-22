package com.minicoy.connect.ui.news

import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.components.TopBarButton
import com.minicoy.connect.ui.components.IslandChip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import com.minicoy.connect.ui.components.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.Switch
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.AnnouncementRepository
import com.minicoy.connect.data.model.AnnouncementInput
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.MinicoyTextField
import com.minicoy.connect.ui.components.PrimaryButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class EditAnnouncementViewModel(private val id: String?, private val repo: AnnouncementRepository) : ViewModel() {
    data class State(
        val loading: Boolean = false,
        val category: NewsCategory = NewsCategory.News,
        val title: String = "",
        val body: String = "",
        val date: LocalDate? = null,
        val time: LocalTime? = null,
        val pinned: Boolean = false,
        val saving: Boolean = false,
        val error: String? = null,
        val done: Boolean = false,
    )

    private val _state = MutableStateFlow(State(loading = id != null))
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        if (id != null) viewModelScope.launch {
            try {
                val item = repo.get(id)
                if (item == null) _state.update { it.copy(done = true) }
                else {
                    val t = parseLocal(item.eventAt)
                    _state.update {
                        it.copy(
                            category = NewsCategory.of(item.category), title = item.title, body = item.body,
                            date = t?.toLocalDate(), time = t?.toLocalTime(), pinned = item.pinned,
                        )
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun onCategory(c: NewsCategory) = _state.update { it.copy(category = c, error = null) }
    fun onTitle(v: String) = _state.update { it.copy(title = v, error = null) }
    fun onBody(v: String) = _state.update { it.copy(body = v, error = null) }
    fun onDate(d: LocalDate) = _state.update { it.copy(date = d, time = it.time ?: LocalTime.of(9, 0), error = null) }
    fun onTime(t: LocalTime) = _state.update { it.copy(time = t, error = null) }
    fun clearWhen() = _state.update { it.copy(date = null, time = null) }
    fun onPinned(v: Boolean) = _state.update { it.copy(pinned = v) }

    fun save() {
        val s = _state.value
        val problem = when {
            s.title.isBlank() -> "Please add a title."
            s.body.isBlank() -> "Please add the details."
            s.category == NewsCategory.Event && s.date == null -> "Events need a date."
            else -> null
        }
        if (problem != null) { _state.update { it.copy(error = problem) }; return }
        val eventAt = s.date?.let {
            ZonedDateTime.of(it, s.time ?: LocalTime.of(9, 0), ZoneId.systemDefault()).toOffsetDateTime().toString()
        }
        val input = AnnouncementInput(s.category.key, s.title.trim(), s.body.trim(), eventAt, s.pinned)
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            try {
                if (id == null) repo.create(input) else repo.update(id, input)
                _state.update { it.copy(done = true) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage(), saving = false) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditAnnouncementScreen(id: String?, isStaff: Boolean, onClose: () -> Unit) {
    val container = appContainer()
    val vm: EditAnnouncementViewModel = viewModel { EditAnnouncementViewModel(id, container.announcementRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    LaunchedEffect(s.done) { if (s.done) onClose() }

    Column(
        Modifier.fillMaxSize()
            .islandPage()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TopBarButton(Icons.Rounded.Close, "Close", onClose, enabled = !s.saving)
            Text(if (id == null) "Share news" else "Edit notice", style = MaterialTheme.typography.titleLarge)
        }
        if (s.loading) {
            Box(Modifier.weight(1f).fillMaxWidth()) { SkeletonCards(2, Modifier.padding(top = 8.dp), withAvatar = false) }
            return@Column
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(8.dp))
            Text("Category", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NewsCategory.entries.forEach { c ->
                    IslandChip(
                        label = c.label,
                        selected = c == s.category,
                        onClick = { vm.onCategory(c) },
                        icon = c.icon,
                        motion = c.motion,
                        accent = c.tone,
                        minHeight = 48.dp,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))

            MinicoyTextField(s.title, vm::onTitle, "Title", maxLength = 120,
                supportingText = when (s.category) {
                    NewsCategory.Transport -> "e.g. MV Kavaratti leaves for Kochi"
                    NewsCategory.Utility -> "e.g. Power cut in Funhilol and Aloodi"
                    NewsCategory.Event -> "e.g. Eid ul-Fitr prayers at the main ground"
                    NewsCategory.News -> null
                })
            Spacer(Modifier.height(16.dp))
            MinicoyTextField(s.body, vm::onBody, "Details", singleLine = false, minLines = 5, maxLength = 4000,
                imeAction = ImeAction.Default, supportingText = "${s.body.length}/4000")
            Spacer(Modifier.height(24.dp))

            Text(
                if (s.category == NewsCategory.Event) "When" else "When (optional)",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PickerField(
                    icon = Icons.Rounded.CalendarMonth,
                    text = s.date?.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)) ?: "Pick date",
                    onClick = { pickDate = true },
                    modifier = Modifier.weight(1.4f),
                )
                PickerField(
                    icon = Icons.Rounded.Schedule,
                    text = s.time?.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)) ?: "Time",
                    onClick = { if (s.date != null) pickTime = true else pickDate = true },
                    modifier = Modifier.weight(1f),
                )
                if (s.date != null) IconButton(onClick = vm::clearWhen) { Icon(Icons.Rounded.Close, contentDescription = "Clear date") }
            }
            Spacer(Modifier.height(24.dp))

            if (isStaff) Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Pin to the top", style = MaterialTheme.typography.titleMedium)
                    Text("For important notices everyone should see first.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(16.dp))
                Switch(checked = s.pinned, onCheckedChange = vm::onPinned)
            }
            if (!isStaff) Text(
                "Everyone on Minicoy Connect will see this. Please share only news you know is true.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            ErrorBanner(s.error)
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            PrimaryButton(if (id == null) "Publish" else "Save changes", vm::save, loading = s.saving)
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (s.date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { vm.onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    if (pickTime) {
        val initial = s.time ?: LocalTime.of(9, 0)
        val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton(onClick = { vm.onTime(LocalTime.of(state.hour, state.minute)); pickTime = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}

@Composable
private fun PickerField(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    }
}
