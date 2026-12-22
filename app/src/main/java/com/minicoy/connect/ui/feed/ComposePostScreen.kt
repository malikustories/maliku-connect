package com.minicoy.connect.ui.feed

import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.components.TopBarButton
import android.content.Context
import android.net.Uri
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.minicoy.connect.data.FeedRepository
import com.minicoy.connect.data.ImageCompressor
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MAX_POST = 4000

class ComposePostViewModel(
    private val repo: FeedRepository,
    private val village: String?,
    private val appContext: Context,
) : ViewModel() {
    data class State(
        val body: String = "",
        val photo: Uri? = null,
        val posting: Boolean = false,
        val error: String? = null,
        val done: Boolean = false,
    ) {
        val canPost get() = body.isNotBlank() && !posting
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun onBody(v: String) { if (v.length <= MAX_POST) _state.update { it.copy(body = v, error = null) } }
    fun onPhoto(uri: Uri?) { if (uri != null) _state.update { it.copy(photo = uri) } }
    fun removePhoto() = _state.update { it.copy(photo = null) }

    fun post() {
        val s = _state.value
        if (!s.canPost) return
        viewModelScope.launch {
            _state.update { it.copy(posting = true, error = null) }
            try {
                val jpeg = s.photo?.let { ImageCompressor.compress(appContext, it, maxSide = 1080) }
                repo.createPost(s.body, village, jpeg)
                _state.update { it.copy(done = true) }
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
        ComposePostViewModel(container.feedRepository, me.village, container.appContext)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPhoto(it) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(s.done) { if (s.done) onClose() }
    LaunchedEffect(Unit) { focus.requestFocus() }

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
            TopBarButton(Icons.Rounded.Close, "Close", onClose, enabled = !s.posting)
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
            Spacer(Modifier.height(16.dp))

            Box {
                if (s.body.isEmpty()) {
                    Text(
                        "What's happening on the island?",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = s.body,
                    onValueChange = vm::onBody,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).focusRequester(focus),
                )
            }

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
            // On its own raft, so the tools stay clear of the waves.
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
