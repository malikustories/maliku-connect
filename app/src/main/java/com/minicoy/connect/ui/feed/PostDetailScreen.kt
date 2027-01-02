package com.minicoy.connect.ui.feed

import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.components.TopBarButton
import com.minicoy.connect.ui.components.type
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.FeedChange
import com.minicoy.connect.data.FeedRepository
import com.minicoy.connect.data.model.Comment
import com.minicoy.connect.data.model.FeedPost
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.timeAgo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PostDetailViewModel(private val postId: String, private val repo: FeedRepository) : ViewModel() {
    data class State(
        val post: FeedPost? = null,
        val comments: List<Comment> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val draft: String = "",
        val replyTo: Comment? = null,
        val sending: Boolean = false,
        val deleted: Boolean = false,
        val message: String? = null,
    ) {
        /** Top-level comments in order, each followed by its replies. */
        val threaded: List<Comment>
            get() {
                val replies = comments.filter { it.parentId != null }.groupBy { it.parentId }
                return comments.filter { it.parentId == null }.flatMap { listOf(it) + replies[it.id].orEmpty() } +
                    // Replies whose parent was removed still show, at the end.
                    comments.filter { it.parentId != null && comments.none { p -> p.id == it.parentId } }
            }
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            repo.changes.collect { c ->
                when (c) {
                    is FeedChange.Updated -> if (c.post.id == postId) _state.update { it.copy(post = c.post) }
                    is FeedChange.Deleted -> if (c.postId == postId) _state.update { it.copy(deleted = true) }
                    is FeedChange.Created -> Unit
                    is FeedChange.AuthorBlocked -> if (c.userId == _state.value.post?.authorId) _state.update { it.copy(deleted = true) }
                }
            }
        }
        // Someone else liked or commented: refresh counts and comments quietly.
        viewModelScope.launch {
            repo.livePostIds.collect { id -> if ((id == null || id == postId) && !_state.value.sending) refreshQuietly() }
        }
    }

    private var refreshJob: kotlinx.coroutines.Job? = null
    private fun refreshQuietly() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            kotlinx.coroutines.delay(400) // bursts of likes → one reload
            try {
                val post = repo.getPost(postId) ?: return@launch
                val comments = repo.comments(postId)
                _state.update { it.copy(post = post, comments = comments) }
                repo.publish(post)
            } catch (_: Exception) { }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val post = repo.getPost(postId)
                if (post == null) _state.update { it.copy(deleted = true) }
                else _state.update { it.copy(post = post, comments = repo.comments(postId)) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun onDraft(v: String) { if (v.length <= 1000) _state.update { it.copy(draft = v) } }

    fun replyTo(c: Comment?) {
        _state.update {
            val mention = c?.authorUsername?.let { u -> "@$u " }.orEmpty()
            it.copy(replyTo = c, draft = if (c != null && it.draft.isBlank()) mention else it.draft)
        }
    }

    fun send() {
        val s = _state.value
        val post = s.post ?: return
        if (s.draft.isBlank() || s.sending) return
        viewModelScope.launch {
            _state.update { it.copy(sending = true) }
            try {
                val c = repo.addComment(postId, s.draft, s.replyTo?.let { it.parentId ?: it.id })
                _state.update { it.copy(comments = it.comments + c, draft = "", replyTo = null) }
                repo.publish(post.copy(commentCount = post.commentCount + 1))
            } catch (e: Exception) {
                _state.update { it.copy(message = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun deleteComment(comment: Comment) {
        val post = _state.value.post ?: return
        viewModelScope.launch {
            try {
                repo.deleteComment(comment.id)
                // Its replies go with it on the server.
                val gone = 1 + _state.value.comments.count { it.parentId == comment.id }
                _state.update { it.copy(comments = it.comments.filterNot { c -> c.id == comment.id || c.parentId == comment.id }) }
                repo.publish(post.copy(commentCount = (post.commentCount - gone).coerceAtLeast(0)))
            } catch (e: Exception) {
                _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun toggleCommentLike(comment: Comment) {
        val liked = !comment.likedByMe
        fun apply(c: Comment, on: Boolean) = c.copy(likedByMe = on, likeCount = (c.likeCount + if (on) 1 else -1).coerceAtLeast(0))
        _state.update { st -> st.copy(comments = st.comments.map { if (it.id == comment.id) apply(it, liked) else it }) }
        viewModelScope.launch {
            try { repo.setCommentLiked(comment.id, liked) } catch (e: Exception) {
                _state.update { st -> st.copy(comments = st.comments.map { if (it.id == comment.id) comment else it }, message = e.toUserMessage()) }
            }
        }
    }

    fun toggleLike() {
        val post = _state.value.post ?: return
        val liked = !post.likedByMe
        repo.publish(post.copy(likedByMe = liked, likeCount = (post.likeCount + if (liked) 1 else -1).coerceAtLeast(0)))
        viewModelScope.launch {
            try { repo.setLiked(postId, liked) } catch (e: Exception) {
                repo.publish(post); _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun toggleSave() {
        val post = _state.value.post ?: return
        val saved = !post.savedByMe
        repo.publish(post.copy(savedByMe = saved))
        viewModelScope.launch {
            try {
                repo.setSaved(postId, saved)
                _state.update { it.copy(message = if (saved) "Saved. Find it in Profile → menu → Saved." else "Removed from saved.") }
            } catch (e: Exception) {
                repo.publish(post); _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun deletePost() {
        val post = _state.value.post ?: return
        viewModelScope.launch {
            try { repo.deletePost(post) } catch (e: Exception) { _state.update { it.copy(message = e.toUserMessage()) } }
        }
    }

    fun blockAuthor() {
        val post = _state.value.post ?: return
        viewModelScope.launch {
            try {
                repo.blockUser(post.authorId)
                _state.update { it.copy(deleted = true) }
            } catch (e: Exception) { _state.update { it.copy(message = e.toUserMessage()) } }
        }
    }

    fun reportComment(comment: Comment, reason: String) {
        viewModelScope.launch {
            _state.update {
                it.copy(message = try {
                    repo.report("comment", comment.id, reason); "Thanks. Moderators will take a look."
                } catch (e: Exception) { e.toUserMessage() })
            }
        }
    }

    fun report(reason: String) {
        viewModelScope.launch {
            _state.update {
                it.copy(message = try {
                    repo.report("post", postId, reason); "Thanks. Moderators will take a look."
                } catch (e: Exception) { e.toUserMessage() })
            }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    postId: String,
    me: Profile,
    onBack: () -> Unit,
    onOpenUser: (String) -> Unit = {},
    onLikers: (String) -> Unit = {},
) {
    val container = appContainer()
    val vm: PostDetailViewModel = viewModel { PostDetailViewModel(postId, container.feedRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(s.deleted) { if (s.deleted) onBack() }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    Box(Modifier.fillMaxSize().islandPage()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Text("Post", style = MaterialTheme.typography.titleLarge)
            }

            val post = s.post
            when {
                s.loading && post == null -> Box(Modifier.weight(1f).fillMaxWidth()) { SkeletonCards(2, Modifier.padding(top = 8.dp)) }
                post == null -> Column(Modifier.weight(1f).padding(24.dp)) { ErrorBanner(s.error ?: "This post is no longer available.") }
                else -> com.minicoy.connect.ui.components.PullToRefreshBox(
                    isRefreshing = s.loading, onRefresh = vm::load, modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    item(key = "post") {
                        PostCard(
                            post = post,
                            canDelete = post.authorId == me.id || me.isStaff,
                            onOpen = {},
                            onLike = vm::toggleLike,
                            onDelete = vm::deletePost,
                            onReport = vm::report,
                            expanded = true,
                            onBlock = if (post.authorId != me.id) vm::blockAuthor else null,
                            onAuthor = onOpenUser,
                            onSave = vm::toggleSave,
                            onLikers = { onLikers(post.id) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    item(key = "comments-title") {
                        Text(
                            if (s.comments.isEmpty()) "No comments yet. Start the conversation." else "Comments",
                            style = if (s.comments.isEmpty()) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                            color = if (s.comments.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
                        )
                    }
                    items(s.threaded, key = { it.id }) { c ->
                        CommentRow(
                            c,
                            isReply = c.parentId != null,
                            canDelete = c.authorId == me.id || me.isStaff,
                            canReport = c.authorId != me.id,
                            onDelete = { vm.deleteComment(c) },
                            onReport = { vm.reportComment(c, it) },
                            onLike = { vm.toggleCommentLike(c) },
                            onReply = { vm.replyTo(c) },
                            onAuthor = { onOpenUser(c.authorId) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                } }
            }

            if (post != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val replying = s.replyTo
                if (replying != null) {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Replying to ${replying.authorUsername?.let { "@$it" } ?: replying.authorName.ifBlank { "comment" }}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { vm.replyTo(null) }) { Icon(Icons.Rounded.Close, "Cancel reply") }
                    }
                }
                val typed = com.minicoy.connect.ui.components.rememberCursorText(s.draft)
                com.minicoy.connect.ui.components.MentionStrip(typed.value, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) { typed.type(it, 1000, vm::onDraft) }
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(me.avatarUrl, me.fullName, 32.dp)
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = typed.value,
                        onValueChange = { typed.type(it, 1000, vm::onDraft) },
                        placeholder = { Text(if (replying != null) "Write a reply…" else "Write a comment…") },
                        modifier = Modifier.weight(1f),
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = vm::send,
                        enabled = s.draft.isNotBlank() && !s.sending,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                            disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.size(48.dp),
                    ) {
                        if (s.sending) CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        else Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = if (replying != null) "Send reply" else "Send comment")
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }
}

@Composable
private fun CommentRow(
    c: Comment,
    isReply: Boolean,
    canDelete: Boolean,
    canReport: Boolean,
    onDelete: () -> Unit,
    onReport: (String) -> Unit,
    onLike: () -> Unit,
    onReply: () -> Unit,
    onAuthor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var reporting by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (reporting) ReportDialog(title = "Report this comment", onDismiss = { reporting = false }, onReport = { reporting = false; onReport(it) })
    if (confirmDelete) com.minicoy.connect.ui.components.AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this comment?") },
        text = { Text(if (isReply) "It will be removed for everyone." else "It will be removed for everyone, with its replies.") },
        confirmButton = { com.minicoy.connect.ui.components.TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
        dismissButton = { com.minicoy.connect.ui.components.TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
    val coral = MaterialTheme.colorScheme.tertiary
    Row(modifier.fillMaxWidth().padding(start = if (isReply) 56.dp else 16.dp, end = 8.dp, top = 6.dp, bottom = 2.dp)) {
        Box(Modifier.clip(CircleShape).clickable(onClickLabel = "Open profile", onClick = onAuthor)) {
            Avatar(c.authorAvatar, c.authorName, if (isReply) 28.dp else 32.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Column(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        c.authorName.ifBlank { "Islander" },
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f, fill = false).clickable(onClick = onAuthor),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    c.authorUsername?.let {
                        Spacer(Modifier.width(6.dp))
                        Text("@$it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    }
                }
                Text(com.minicoy.connect.ui.components.tapText(c.body), style = MaterialTheme.typography.bodyMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(timeAgo(c.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, end = 4.dp))
                Text(
                    "Reply", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onReply).padding(horizontal = 8.dp, vertical = 10.dp),
                )
                if (canDelete) Text(
                    "Delete", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { confirmDelete = true }.padding(horizontal = 8.dp, vertical = 10.dp),
                ) else if (canReport) Text(
                    "Report", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { reporting = true }.padding(horizontal = 8.dp, vertical = 10.dp),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 4.dp)) {
            IconButton(onClick = onLike, modifier = Modifier.size(40.dp)) {
                Icon(
                    if (c.likedByMe) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (c.likedByMe) "Unlike comment" else "Like comment",
                    tint = if (c.likedByMe) coral else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (c.likeCount > 0) Text(c.likeCount.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
