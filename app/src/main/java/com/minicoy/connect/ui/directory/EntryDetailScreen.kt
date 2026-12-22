package com.minicoy.connect.ui.directory

import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.R
import androidx.compose.ui.res.painterResource
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.components.TopBarButton
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.motion.AnimatedIcon
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import com.minicoy.connect.ui.components.AlertDialog
import com.minicoy.connect.ui.components.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import com.minicoy.connect.ui.components.DropdownMenu
import com.minicoy.connect.ui.components.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.DirectoryChange
import com.minicoy.connect.data.DirectoryRepository
import com.minicoy.connect.data.FeedRepository
import com.minicoy.connect.data.Phones
import com.minicoy.connect.data.model.DirectoryEntry
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.feed.ReportDialog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EntryDetailViewModel(
    private val id: String,
    private val repo: DirectoryRepository,
    private val feedRepo: FeedRepository,
) : ViewModel() {
    data class State(
        val entry: DirectoryEntry? = null,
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
                    is DirectoryChange.Saved -> if (c.entry.id == id) _state.update { it.copy(entry = c.entry) }
                    is DirectoryChange.Deleted -> if (c.id == id) _state.update { it.copy(gone = true) }
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val e = repo.get(id)
                _state.update { if (e == null) it.copy(gone = true) else it.copy(entry = e) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun toggleVerified() = act {
        val e = _state.value.entry ?: return@act
        repo.setVerified(id, !e.verified)
        _state.update { it.copy(message = if (e.verified) "Verification removed" else "Marked as verified") }
    }

    fun delete() = act { repo.delete(id) }

    fun report(reason: String) = act {
        feedRepo.report("directory", id, reason)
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
fun EntryDetailScreen(
    id: String,
    myId: String,
    isStaff: Boolean,
    onEdit: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit,
) {
    val container = appContainer()
    val vm: EntryDetailViewModel = viewModel {
        EntryDetailViewModel(id, container.directoryRepository, container.feedRepository)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }

    LaunchedEffect(s.gone) { if (s.gone) onBack() }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    val entry = s.entry
    val isOwner = entry?.ownerId == myId
    val canManage = isOwner || isStaff

    Box(Modifier.fillMaxSize().islandPage()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Spacer(Modifier.weight(1f))
                if (entry != null) {
                    IconButton(onClick = { share(context, entry) }) { Icon(Icons.Rounded.Share, contentDescription = "Share contact") }
                    if (canManage) IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (isStaff) DropdownMenuItem(
                                text = { Text(if (entry.verified) "Remove verification" else "Mark as verified") },
                                leadingIcon = { Icon(Icons.Rounded.Verified, null) },
                                onClick = { menu = false; vm.toggleVerified() },
                            )
                            if (canManage) DropdownMenuItem(
                                text = { Text("Delete listing") },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                            if (!isOwner) DropdownMenuItem(
                                text = { Text("Report") },
                                leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                                onClick = { menu = false; reporting = true },
                            )
                        }
                    }
                }
            }

            when {
                entry == null && s.loading -> Box(Modifier.fillMaxSize()) { SkeletonCards(2, Modifier.padding(top = 8.dp)) }
                entry == null -> Column(Modifier.padding(24.dp)) {
                    ErrorBanner(s.error ?: "This listing is no longer available.")
                    Spacer(Modifier.height(16.dp))
                    SecondaryButton("Try again", vm::load)
                }
                else -> {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                        Details(entry, isOwner, onMessage = { onMessage(entry.ownerId) })
                    }
                    ContactButtons(entry, context)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this listing?") },
            text = { Text("It will be removed from the directory for everyone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (reporting) {
        ReportDialog(
            title = "Report this listing",
            onDismiss = { reporting = false },
            onReport = { reporting = false; vm.report(it) },
        )
    }
}

@Composable
private fun Details(entry: DirectoryEntry, isOwner: Boolean, onMessage: () -> Unit) {
    val cat = DirectoryCategory.of(entry.category)
    Spacer(Modifier.height(8.dp))
    CategoryIcon(cat, 72.dp)
    Spacer(Modifier.height(16.dp))
    Text(entry.name, style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.background(cat.tone.copy(alpha = 0.12f), CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AnimatedIcon(cat.icon, cat.motion, cat.tone, Modifier.size(16.dp), intensity = 0.7f)
            Text(cat.label, style = MaterialTheme.typography.labelMedium, color = cat.tone)
        }
        if (entry.verified) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VerifiedMark()
            Text("Verified", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }

    Spacer(Modifier.height(24.dp))
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp)).padding(vertical = 8.dp),
    ) {
        entry.village?.let { InfoRow(Icons.Rounded.Place, "Village", it) }
        entry.phone?.let { InfoRow(Icons.Rounded.Call, "Phone", Phones.pretty(it)) }
        entry.whatsapp?.takeIf { it != entry.phone }?.let {
            InfoRow(Icons.AutoMirrored.Rounded.Chat, "WhatsApp", Phones.pretty(it), WhatsAppGreen)
        }
    }

    entry.description?.takeIf { it.isNotBlank() }?.let {
        Spacer(Modifier.height(24.dp))
        Text("About", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(it, style = MaterialTheme.typography.bodyLarge)
    }

    Spacer(Modifier.height(24.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(entry.owner?.avatarUrl, entry.owner?.fullName.orEmpty(), 32.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            if (isOwner) "Listed by you" else "Listed by ${entry.owner?.fullName?.ifBlank { null } ?: "an islander"}" +
                (entry.owner?.username?.let { " (@$it)" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (!isOwner) TextButton(onClick = onMessage) {
            Icon(Icons.Rounded.ChatBubbleOutline, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Message")
        }
    }
    if (!entry.verified) {
        Spacer(Modifier.height(8.dp))
        Text(
            "Not yet verified by a moderator. Check details before paying anyone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(32.dp))
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String, tint: Color = MaterialTheme.colorScheme.primary) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Call and WhatsApp sit at the bottom, in the thumb zone. */
@Composable
private fun ContactButtons(entry: DirectoryEntry, context: Context) {
    val wa = entry.whatsapp
    if (entry.phone == null && wa == null) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        entry.phone?.let { phone ->
            Button(
                onClick = { dial(context, phone) },
                shape = CircleShape,
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            ) {
                Icon(Icons.Rounded.Call, null)
                Spacer(Modifier.width(8.dp))
                Text("Call", style = MaterialTheme.typography.titleMedium)
            }
        }
        wa?.let { number ->
            Button(
                onClick = { openWhatsApp(context, number) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            ) {
                Icon(painterResource(R.drawable.ic_whatsapp), "WhatsApp", Modifier.size(28.dp))
            }
        }
    }
}

private fun share(context: Context, e: DirectoryEntry) {
    val cat = DirectoryCategory.of(e.category)
    val lines = buildList {
        add("📇 ${e.name} (${cat.label}${e.village?.let { ", $it" } ?: ""})")
        e.phone?.let { add("📞 ${Phones.pretty(it)}") }
        e.whatsapp?.takeIf { it != e.phone }?.let { add("💬 WhatsApp ${Phones.pretty(it)}") }
        e.description?.takeIf { it.isNotBlank() }?.let { add(""); add(it) }
        add(""); add("— from the Minicoy Connect directory")
    }
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n"))
    context.startActivity(Intent.createChooser(send, "Share contact"))
}
