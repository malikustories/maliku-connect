package com.minicoy.connect.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import com.minicoy.connect.ui.components.DropdownMenu
import com.minicoy.connect.ui.components.DropdownMenuItem
import com.minicoy.connect.ui.components.FilledIconButton
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import com.minicoy.connect.ui.components.type
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.minicoy.connect.data.OutgoingFile
import com.minicoy.connect.data.model.ChatMessage
import com.minicoy.connect.data.model.formatDuration
import com.minicoy.connect.data.toUserMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChatComposer(
    value: String,
    onValueChange: (String) -> Unit,
    replyTo: ChatMessage?,
    replyName: String?,
    editing: ChatMessage?,
    onCancelReply: () -> Unit,
    onCancelEdit: () -> Unit,
    onSend: () -> Unit,
    onFile: (OutgoingFile, caption: String) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var attachMenu by remember { mutableStateOf(false) }
    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    DisposableEffect(recorder) { onDispose { recorder.cancel() } }
    LaunchedEffect(recording) { while (recording) { elapsed = recorder.elapsedMs; delay(200) } }

    fun handlePicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val caption = value
        scope.launch {
            uris.forEachIndexed { i, uri ->
                try {
                    val f = ChatFiles.read(context, uri)
                    onFile(f, if (i == 0) caption else "")
                    if (i == 0 && caption.isNotEmpty()) onValueChange("")
                } catch (e: Exception) {
                    onError(if (e is ChatFiles.TooBig) e.message!! else "Couldn't attach that: ${e.toUserMessage()}")
                }
            }
        }
    }
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { handlePicked(it) }
    val pickDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { handlePicked(it.take(10)) }

    fun startRecording() {
        try {
            recorder.start(); recording = true; elapsed = 0
        } catch (e: Exception) {
            onError("Couldn't start recording")
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else onError("Allow the microphone to send voice messages")
    }

    val typed = com.minicoy.connect.ui.components.rememberCursorText(value)
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        if (!recording) com.minicoy.connect.ui.components.MentionStrip(typed.value, Modifier.fillMaxWidth().padding(top = 4.dp)) { typed.type(it, 4000, onValueChange) }
        // Reply / edit banner
        AnimatedVisibility(replyTo != null || editing != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            val isEdit = editing != null
            val target = editing ?: replyTo
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(4.dp).height(40.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(12.dp))
                Icon(if (isEdit) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isEdit) "Edit message" else "Replying to ${replyName ?: "message"}",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        target?.preview()?.ifBlank { "Message" } ?: "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = if (isEdit) onCancelEdit else onCancelReply) {
                    Icon(Icons.Rounded.Close, contentDescription = if (isEdit) "Cancel edit" else "Cancel reply")
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
            AnimatedContent(recording, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "rec", modifier = Modifier.weight(1f)) { rec ->
                if (rec) {
                    RecordingBar(elapsed, onCancel = { recorder.cancel(); recording = false })
                } else Row(verticalAlignment = Alignment.Bottom) {
                    if (editing == null) Box {
                        IconButton(onClick = { attachMenu = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Attach", tint = MaterialTheme.colorScheme.primary)
                        }
                        DropdownMenu(attachMenu, onDismissRequest = { attachMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Photos and videos") }, leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, null) },
                                onClick = { attachMenu = false; pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                            )
                            DropdownMenuItem(
                                text = { Text("Document") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.InsertDriveFile, null) },
                                onClick = { attachMenu = false; pickDoc.launch(arrayOf("*/*")) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = typed.value,
                        onValueChange = { typed.type(it, 4000, onValueChange) },
                        placeholder = { Text(if (editing != null) "Edit message" else "Message") },
                        maxLines = 5,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            val showSend = recording || value.isNotBlank() || editing != null
            val pop by animateFloatAsState(if (showSend) 1f else 0.92f, label = "pop")
            AnimatedContent(
                when { recording -> 2; showSend -> 1; else -> 0 },
                transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) },
                label = "action",
            ) { mode ->
                FilledIconButton(
                    onClick = {
                        when (mode) {
                            2 -> { recording = false; recorder.stop()?.let { onFile(it, "") } ?: onError("Hold on a little longer to record") }
                            1 -> onSend()
                            else -> if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
                                    else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.size(52.dp).scale(pop),
                ) {
                    when (mode) {
                        2 -> Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send voice message")
                        1 -> Icon(if (editing != null) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Send, contentDescription = if (editing != null) "Save edit" else "Send")
                        else -> Icon(Icons.Rounded.Mic, contentDescription = "Record voice message")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingBar(elapsed: Long, onCancel: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "rec").animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "dot")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.08f)).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).background(Color(0xFFD64545).copy(alpha = pulse.value), CircleShape))
        Spacer(Modifier.width(12.dp))
        Text("Recording  ${formatDuration(elapsed.toInt())}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onCancel) { Icon(Icons.Rounded.Delete, contentDescription = "Discard recording", tint = MaterialTheme.colorScheme.error) }
    }
}
