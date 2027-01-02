package com.minicoy.connect.ui.news

import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.components.TopBarButton
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import com.minicoy.connect.ui.components.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.AnnouncementRepository
import com.minicoy.connect.data.NewsChange
import com.minicoy.connect.data.model.Announcement
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.components.timeAgo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AnnouncementDetailViewModel(
    private val id: String,
    private val repo: AnnouncementRepository,
    private val feedRepo: com.minicoy.connect.data.FeedRepository,
) : ViewModel() {
    data class State(
        val item: Announcement? = null,
        val loading: Boolean = true,
        val error: String? = null,
        val busy: Boolean = false,
        val gone: Boolean = false,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            repo.changes.collect { c ->
                when (c) {
                    is NewsChange.Saved -> if (c.item.id == id) _state.update { it.copy(item = c.item) }
                    is NewsChange.Deleted -> if (c.id == id) _state.update { it.copy(gone = true) }
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val item = repo.get(id)
                _state.update { if (item == null) it.copy(gone = true) else it.copy(item = item) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun togglePin() = act {
        val item = _state.value.item ?: return@act
        repo.setPinned(id, !item.pinned)
        _state.update { it.copy(message = if (item.pinned) "Unpinned" else "Pinned to the top") }
    }

    fun delete() = act { repo.delete(id) }

    fun report(reason: String) = act {
        feedRepo.report("announcement", id, reason)
        _state.update { it.copy(message = "Thanks. A moderator will take a look.") }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun act(block: suspend () -> Unit) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try { block() } catch (e: Exception) { _state.update { it.copy(message = e.toUserMessage()) } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
}

@Composable
fun AnnouncementDetailScreen(id: String, myId: String, isStaff: Boolean, onEdit: () -> Unit, onBack: () -> Unit) {
    val container = appContainer()
    val vm: AnnouncementDetailViewModel = viewModel { AnnouncementDetailViewModel(id, container.announcementRepository, container.feedRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }

    LaunchedEffect(s.gone) { if (s.gone) onBack() }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    Box(Modifier.fillMaxSize().islandPage()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Spacer(Modifier.weight(1f))
                s.item?.let { item ->
                    IconButton(onClick = { share(context, item) }) { Icon(Icons.Rounded.Share, contentDescription = "Share") }
                    val isAuthor = item.authorId == myId
                    if (isStaff) {
                        IconButton(onClick = vm::togglePin, enabled = !s.busy) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = if (item.pinned) "Unpin" else "Pin",
                                tint = if (item.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (isStaff || isAuthor) {
                        IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
                        IconButton(onClick = { confirmDelete = true }, enabled = !s.busy) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete")
                        }
                    }
                    if (!isAuthor) {
                        IconButton(onClick = { reporting = true }, enabled = !s.busy) {
                            Icon(Icons.Rounded.Flag, contentDescription = "Report")
                        }
                    }
                }
            }

            val item = s.item
            when {
                item == null && s.loading -> Box(Modifier.fillMaxSize()) { SkeletonCards(2, Modifier.padding(top = 8.dp), withAvatar = false) }
                item == null -> Column(Modifier.padding(24.dp)) {
                    ErrorBanner(s.error ?: "This notice is no longer available.")
                    Spacer(Modifier.height(16.dp))
                    SecondaryButton("Try again", vm::load)
                }
                else -> Detail(item, onAddToCalendar = { addToCalendar(context, item) })
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
    }

    if (reporting) {
        com.minicoy.connect.ui.feed.ReportDialog(
            title = "Report this notice",
            onDismiss = { reporting = false },
            onReport = { reporting = false; vm.report(it) },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this notice?") },
            text = { Text("It will be removed for everyone. This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Detail(item: Announcement, onAddToCalendar: () -> Unit) {
    val cat = NewsCategory.of(item.category)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryBadge(cat)
            SourceBadge(item.official)
            if (item.pinned) Text("Pinned", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(16.dp))
        Text(item.title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(item.author?.avatarUrl, item.author?.fullName.orEmpty(), 32.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                listOfNotNull(
                    item.author?.fullName?.ifBlank { null } ?: "An islander",
                    item.author?.username?.let { "@$it" },
                    timeAgo(item.createdAt),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        parseLocal(item.eventAt)?.let { t ->
            Spacer(Modifier.height(24.dp))
            Row(
                Modifier.fillMaxWidth()
                    .background(cat.tone.copy(alpha = 0.06f), RoundedCornerShape(24.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DateBlock(item.eventAt, cat.tone)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.dayLabel(), style = MaterialTheme.typography.titleMedium)
                    Text(t.timeLabel(), style = MaterialTheme.typography.bodyMedium, color = cat.tone)
                }
                TextButton(onClick = onAddToCalendar) {
                    Icon(Icons.Rounded.EventAvailable, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add to calendar")
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(com.minicoy.connect.ui.components.tapText(item.body), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(48.dp))
    }
}

private fun share(context: Context, item: Announcement) {
    val time = parseLocal(item.eventAt)?.let { "\n🗓 ${it.dayLabel()}, ${it.timeLabel()}" }.orEmpty()
    val text = "📢 ${item.title}$time\n\n${item.body}\n\n— shared from Minicoy Connect"
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Share notice"))
}

private fun addToCalendar(context: Context, item: Announcement) {
    val start = parseLocal(item.eventAt) ?: return
    val intent = Intent(Intent.ACTION_INSERT)
        .setData(CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start.plusHours(1).toInstant().toEpochMilli())
        .putExtra(CalendarContract.Events.TITLE, item.title)
        .putExtra(CalendarContract.Events.DESCRIPTION, item.body)
        .putExtra(CalendarContract.Events.EVENT_LOCATION, "Minicoy, Lakshadweep")
    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
}
