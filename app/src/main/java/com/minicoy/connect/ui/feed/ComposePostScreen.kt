package com.minicoy.connect.ui.feed

import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.components.TopBarButton
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import com.minicoy.connect.ui.components.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.minicoy.connect.data.FeedRepository
import com.minicoy.connect.data.PostDrafts
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_POST = 4000

class ComposePostViewModel(
    private val repo: FeedRepository,
    private val village: String?,
    private val drafts: PostDrafts,
) : ViewModel() {
    data class State(
        val body: String = "",
        val photo: Uri? = null,
        val posting: Boolean = false,
        /** Opened with something written earlier. */
        val restored: Boolean = false,
        val error: String? = null,
        val done: Boolean = false,
    ) {
        val canPost get() = body.isNotBlank() && !posting
        val hasSomething get() = body.isNotBlank() || photo != null
    }

    private val _state = MutableStateFlow(drafts.read().let { d -> if (d == null) State() else State(body = d.body, photo = d.photo, restored = true) })
    val state: StateFlow<State> = _state.asStateFlow()
    private var saving: Job? = null
    private var copying: Job? = null

    fun onBody(v: String) {
        if (v.length > MAX_POST || _state.value.posting) return
        _state.update { it.copy(body = v, error = null) }
        saving?.cancel()
        saving = viewModelScope.launch { delay(400); withContext(Dispatchers.IO) { save() } }
    }

    fun onPhoto(uri: Uri?) {
        if (uri == null) return
        _state.update { it.copy(photo = uri, error = null) }
        // Copied even if the screen closes meanwhile, so the photo is still there next time.
        copying = viewModelScope.launch {
            withContext(NonCancellable) {
                val kept = try { drafts.keep(uri) } catch (_: Exception) {
                    _state.update { if (it.photo == uri) it.copy(photo = null, error = "That photo couldn't be opened. Please pick another one.") else it }
                    return@withContext
                }
                _state.update { if (it.photo == uri) it.copy(photo = kept) else it }
                withContext(Dispatchers.IO) { save() }
            }
        }
    }

    fun removePhoto() { _state.update { it.copy(photo = null) }; save() }

    /** Throws the draft away and starts with an empty page. */
    fun startOver() {
        saving?.cancel()
        _state.value = State()
        drafts.clear()
    }

    private fun save() { val s = _state.value; if (!s.done) drafts.write(s.body, s.photo) }

    override fun onCleared() = save()

    fun post() {
        val s = _state.value
        if (!s.canPost) return
        viewModelScope.launch {
            _state.update { it.copy(posting = true, error = null) }
            try {
                copying?.join()
                val photo = _state.value.photo
                if (s.photo != null && photo == null) { _state.update { it.copy(posting = false) }; return@launch }   // couldn't be opened; the reason is on screen
                repo.createPost(s.body, village, photo?.let { drafts.jpeg(it) })
                saving?.cancel()
                _state.update { it.copy(done = true) }
                drafts.clear()
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage(), posting = false) }
            }
        }
    }
}

@Composable
fun ComposePostScreen(me: Profile, onClose: () -> Unit) {
    val container = appContainer()
    val vm: ComposePostViewModel = viewModel {
        ComposePostViewModel(container.feedRepository, me.village, container.postDrafts)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Leaving keeps what was written; say so, so nobody thinks it was sent or lost.
    val leave = {
        if (s.hasSomething) Toast.makeText(context, "Saved as a draft", Toast.LENGTH_SHORT).show()
        onClose()
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPhoto(it) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(s.done) { if (s.done) onClose() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = leave)

    Column(
        Modifier.fillMaxSize()
            .islandPage()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Top bar: close · title · Post
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopBarButton(Icons.Rounded.Close, "Close", leave, enabled = !s.posting)
            Text("New post", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Button(
                onClick = vm::post,
                enabled = s.canPost,
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 40.dp).padding(end = 8.dp),
            ) {
                if (s.posting) CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                else Text("Post")
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(me.avatarUrl, me.fullName, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(me.fullName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Posting from ${me.village ?: "Minicoy"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (s.restored && s.hasSomething) Row(
                Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Your draft from last time", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = vm::startOver, enabled = !s.posting) { Text("Start over") }
            }
            Spacer(Modifier.height(16.dp))

            // A restored draft carries on from its end, not in front of its first word.
            var text by remember { mutableStateOf(TextFieldValue(s.body, TextRange(s.body.length))) }
            LaunchedEffect(s.body) { val now = vm.state.value.body; if (now != text.text) text = TextFieldValue(now, TextRange(now.length)) }
            val put: (TextFieldValue) -> Unit = { new ->
                if (new.text != text.text) vm.onBody(new.text)
                if (vm.state.value.body == new.text) text = new   // too long, or being sent: stays as it was
            }
            Box {
                if (s.body.isEmpty()) {
                    Text(
                        "What's happening on the island?",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = put,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).focusRequester(focus),
                )
            }

            com.minicoy.connect.ui.components.MentionStrip(text, onPick = put)
            com.minicoy.connect.ui.components.MentionButton(enabled = !s.posting) { put(com.minicoy.connect.ui.components.startMention(text)); runCatching { focus.requestFocus() } }

            s.photo?.let { uri ->
                Spacer(Modifier.height(16.dp))
                Box {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Selected photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(16.dp)),
                    )
                    IconButton(
                        onClick = vm::removePhoto,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f), CircleShape),
                    ) { Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = MaterialTheme.colorScheme.onSecondary) }
                }
            }
            Spacer(Modifier.height(16.dp))
            ErrorBanner(s.error)
            Spacer(Modifier.height(16.dp))
        }

        // Bottom tools in the thumb zone
        Row(
            // The tools sit on their own raft.
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                .islandCard(RoundedCornerShape(22.dp), 10.dp).background(MaterialTheme.colorScheme.surface).padding(start = 4.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(
                onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !s.posting,
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (s.photo == null) "Add photo" else "Change photo")
            }
            Text(
                "${s.body.length}/$MAX_POST",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
