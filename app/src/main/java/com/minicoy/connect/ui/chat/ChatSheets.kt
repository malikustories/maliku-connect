package com.minicoy.connect.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Shortcut
import com.minicoy.connect.ui.components.AlertDialog
import com.minicoy.connect.ui.components.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.minicoy.connect.data.ChatRepository
import com.minicoy.connect.data.model.ChatMessage
import com.minicoy.connect.data.model.ConversationSummary
import com.minicoy.connect.data.model.Person
import com.minicoy.connect.data.model.previewOf
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.motion.pressScale

/** Long-press menu for a message: quick reactions on top, then what you can do with it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
    message: ChatMessage,
    mine: Boolean,
    myReaction: String?,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onEdit: () -> Unit,
    onInfo: () -> Unit,
    onDeleteForMe: () -> Unit,
    onUnsend: () -> Unit,
    onReport: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(
                message.preview().ifBlank { "Message" },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ChatViewModel.QUICK_REACTIONS.forEach { e ->
                    val picked = myReaction == e
                    Box(
                        Modifier.size(48.dp).pressScale(0.85f).clip(CircleShape)
                            .background(if (picked) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .clickable(onClickLabel = if (picked) "Remove reaction" else "React $e") { onReact(e) },
                        contentAlignment = Alignment.Center,
                    ) { Text(e, style = MaterialTheme.typography.titleLarge) }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SheetAction(Icons.AutoMirrored.Rounded.Reply, "Reply", onReply)
            if (message.body.isNotBlank()) SheetAction(Icons.Rounded.ContentCopy, "Copy text", onCopy)
            SheetAction(Icons.Rounded.Shortcut, "Forward", onForward)
            if (canEdit) SheetAction(Icons.Rounded.Edit, "Edit", onEdit)
            if (mine) SheetAction(Icons.Rounded.Info, "Message info", onInfo)
            SheetAction(Icons.Rounded.Delete, "Delete for me", onDeleteForMe)
            if (mine) SheetAction(Icons.Rounded.DeleteForever, "Unsend for everyone", onUnsend, danger = true)
            if (!mine) SheetAction(Icons.Rounded.Flag, "Report", onReport, danger = true)
        }
    }
}

@Composable
fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit, danger: Boolean = false) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (danger) tint else MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(20.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) {
                Text(confirm, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Pick chats to forward a message to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardSheet(repo: ChatRepository, currentId: String, onDismiss: () -> Unit, onSend: (List<String>) -> Unit) {
    val chats by produceState<Result<List<ConversationSummary>>?>(null) { value = runCatching { repo.conversations() } }
    var query by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp)) {
            Text("Forward to", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp, bottom = 12.dp))
            OutlinedTextField(
                query, { query = it.take(40) }, singleLine = true, placeholder = { Text("Search chats") },
                shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.size(8.dp))
            val list = chats?.getOrNull().orEmpty().filter { it.id != currentId && it.displayName.contains(query.trim(), ignoreCase = true) }
            when {
                chats == null -> Box(Modifier.fillMaxWidth().heightIn(min = 160.dp), contentAlignment = Alignment.Center) { Text("Loading chats…") }
                chats!!.isFailure -> Text(chats!!.exceptionOrNull()!!.toUserMessage(), modifier = Modifier.padding(16.dp))
                list.isEmpty() -> Text("No other chats yet", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(list, key = { it.id }) { c ->
                        val on = c.id in picked
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp))
                                .clickable(onClickLabel = if (on) "Unselect" else "Select") { if (on) picked.remove(c.id) else if (picked.size < 10) picked.add(c.id) }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (c.isGroup) GroupAvatar(44.dp) else Avatar(c.otherAvatar, c.displayName, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(c.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(
                                if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                                tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }
            Button(
                onClick = { onSend(picked.toList()) },
                enabled = picked.isNotEmpty(),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 52.dp).pressScale(),
            ) { Text(if (picked.size > 1) "Send to ${picked.size} chats" else "Send") }
        }
    }
}

/** Who has read one of my messages. */
@Composable
fun MessageInfoDialog(readers: List<Pair<Person, Boolean>>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Message info") },
        text = {
            if (readers.isEmpty()) Text("Nobody else is in this chat.")
            else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                val (read, notYet) = readers.partition { it.second }
                if (read.isNotEmpty()) item { Text("Read by", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                items(read, key = { "r" + it.first.id }) { PersonLine(it.first) }
                if (notYet.isNotEmpty()) item {
                    Text("Delivered to", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp))
                }
                items(notYet, key = { "n" + it.first.id }) { PersonLine(it.first) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun PersonLine(p: Person) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(p.avatarUrl, p.fullName, 32.dp)
        Spacer(Modifier.width(12.dp))
        Text(p.fullName, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Mute options for a chat. Without push notifications this mainly keeps it out of the unread badge. */
@Composable
fun MuteDialog(onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(8 to "8 hours", 168 to "1 week", -1 to "Always", 0 to "Unmute")
    var choice by remember { mutableStateOf(8) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mute this chat") },
        text = {
            Column {
                Text("Muted chats don't count towards your unread badge.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.size(8.dp))
                options.forEach { (h, label) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { choice = h },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == h, onClick = { choice = h })
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDismiss(); onPick(choice) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Full-screen photo with pinch to zoom and double tap. */
@Composable
fun ImageViewer(path: String, caption: String, mediaUrl: suspend (String) -> String?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val url by produceState<String?>(null, path) { value = mediaUrl(path) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    LaunchedEffect(path) { scale = 1f; offset = Offset.Zero }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            url?.let { u ->
                AsyncImage(
                    model = remember(u) { ImageRequest.Builder(ctx).data(u).memoryCacheKey(path).diskCacheKey(path).build() },
                    contentDescription = caption.ifBlank { "Photo" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f }) }
                        .transformable(state)
                        .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.statusBarsPadding().padding(8.dp).align(Alignment.TopStart)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
            }
            if (caption.isNotBlank()) Text(
                caption, color = Color.White, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.5f))
                    .navigationBarsPadding().padding(16.dp),
            )
        }
    }
}

/** "last seen today at 2:05 PM" style labels. */
fun lastSeenLabel(raw: String?): String? {
    val t = com.minicoy.connect.ui.components.parseTimestamp(raw)?.atZoneSameInstant(java.time.ZoneId.systemDefault()) ?: return null
    val today = java.time.LocalDate.now()
    val time = t.format(timeFmt)
    return when (t.toLocalDate()) {
        today -> "last seen today at $time"
        today.minusDays(1) -> "last seen yesterday at $time"
        else -> "last seen " + t.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH))
    }
}

fun listPreview(c: ConversationSummary, myId: String): String {
    val p = previewOf(c.lastKind, c.lastBody)
    return when {
        c.lastAt == null -> if (c.isGroup) "Group created" else "Say salaam"
        c.lastSenderId == myId -> "You: $p"
        else -> p
    }
}
