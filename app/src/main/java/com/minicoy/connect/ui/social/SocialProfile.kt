package com.minicoy.connect.ui.social

import com.minicoy.connect.ui.sea.islandPage
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.ui.unit.sp
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Place
import com.minicoy.connect.ui.components.AlertDialog
import com.minicoy.connect.ui.components.Button
import androidx.compose.material3.ButtonDefaults
import com.minicoy.connect.ui.components.DropdownMenu
import com.minicoy.connect.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.minicoy.connect.data.FeedChange
import com.minicoy.connect.data.FeedRepository
import com.minicoy.connect.data.ProfileRepository
import com.minicoy.connect.data.model.FeedPost
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.model.ProfileCard
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.components.TopBarButton
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.feed.PostCard
import com.minicoy.connect.ui.feed.ReportDialog
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.motion.pressScale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------------------------- view model

class UserProfileViewModel(
    private val userId: String,
    private val profiles: ProfileRepository,
    private val feed: FeedRepository,
    /** Given for my own profile only: it then opens from the last saved copy. */
    private val cache: com.minicoy.connect.data.OfflineCache? = null,
) : ViewModel() {

    @kotlinx.serialization.Serializable
    private data class Saved(val card: ProfileCard, val posts: List<FeedPost>)

    data class State(
        val card: ProfileCard? = null,
        val posts: List<FeedPost> = emptyList(),
        val loading: Boolean = true,
        val following: Boolean = false, // a follow/unfollow request in flight
        val error: String? = null,
        val message: String? = null,
        val gone: Boolean = false,
    )

    private val _state = MutableStateFlow(cache?.read<Saved>("my_profile")?.takeIf { it.card.id == userId }?.let { State(card = it.card, posts = it.posts) } ?: State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            feed.changes.collect { c ->
                when (c) {
                    is FeedChange.Updated -> _state.update { s -> s.copy(posts = s.posts.map { if (it.id == c.post.id) c.post else it }) }
                    is FeedChange.Deleted -> _state.update { s ->
                        if (s.posts.none { it.id == c.postId }) s
                        else s.copy(posts = s.posts.filterNot { it.id == c.postId }, card = s.card?.let { it.copy(postsCount = (it.postsCount - 1).coerceAtLeast(0)) })
                    }
                    is FeedChange.Created -> if (c.post.authorId == userId) _state.update { s ->
                        s.copy(posts = listOf(c.post) + s.posts, card = s.card?.let { it.copy(postsCount = it.postsCount + 1) })
                    }
                    is FeedChange.AuthorBlocked -> if (c.userId == userId) _state.update { it.copy(gone = true) }
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val card = profiles.card(userId)
                if (card == null) {
                    _state.update { it.copy(card = null, error = "This profile isn't available.") }
                } else {
                    val posts = if (card.canView) feed.postsBy(userId) else emptyList()
                    _state.update { it.copy(card = card, posts = posts) }
                    cache?.write("my_profile", Saved(card, posts))
                }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    /** Follow, or ask to follow a private account. Unfollow / cancel request if already sent. */
    fun toggleFollow() {
        val card = _state.value.card ?: return
        if (_state.value.following) return
        viewModelScope.launch {
            _state.update { it.copy(following = true) }
            try {
                if (card.myStatus == null) {
                    val status = profiles.follow(userId)
                    _state.update {
                        it.copy(
                            card = card.copy(myStatus = status, followersCount = card.followersCount + if (status == "accepted") 1 else 0),
                            message = if (status == "pending") "Request sent. You'll see their posts once they accept." else null,
                        )
                    }
                    if (status == "accepted" && !card.canView) load()
                } else {
                    profiles.unfollow(userId)
                    val wasFollowing = card.myStatus == "accepted"
                    _state.update {
                        it.copy(card = card.copy(myStatus = null, followersCount = (card.followersCount - if (wasFollowing) 1 else 0).coerceAtLeast(0)))
                    }
                    if (wasFollowing && card.isPrivate) load()
                }
            } catch (e: Exception) {
                _state.update { it.copy(message = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(following = false) }
            }
        }
    }

    fun toggleLike(post: FeedPost) {
        val liked = !post.likedByMe
        feed.publish(post.copy(likedByMe = liked, likeCount = (post.likeCount + if (liked) 1 else -1).coerceAtLeast(0)))
        viewModelScope.launch {
            try { feed.setLiked(post.id, liked) } catch (e: Exception) {
                feed.publish(post); _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun toggleSave(post: FeedPost) {
        val saved = !post.savedByMe
        feed.publish(post.copy(savedByMe = saved))
        viewModelScope.launch {
            try { feed.setSaved(post.id, saved) } catch (e: Exception) {
                feed.publish(post); _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun deletePost(post: FeedPost) {
        viewModelScope.launch {
            try { feed.deletePost(post) } catch (e: Exception) { _state.update { it.copy(message = e.toUserMessage()) } }
        }
    }

    fun reportPost(post: FeedPost, reason: String) = report("post", post.id, reason)
    fun reportUser(reason: String) = report("profile", userId, reason)

    private fun report(type: String, id: String, reason: String) {
        viewModelScope.launch {
            _state.update {
                it.copy(message = try { feed.report(type, id, reason); "Thanks. Moderators will take a look." } catch (e: Exception) { e.toUserMessage() })
            }
        }
    }

    fun block() {
        viewModelScope.launch {
            try { feed.blockUser(userId) } catch (e: Exception) { _state.update { it.copy(message = e.toUserMessage()) } }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

// ---------------------------------------------------------------------------------- screens

/** Someone else's profile (or mine, opened from a post). */
@Composable
fun UserProfileScreen(
    userId: String,
    me: Profile,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenUser: (String) -> Unit,
    onPeople: (userId: String, kind: String) -> Unit,
    onMessage: (String) -> Unit,
    onLikers: (String) -> Unit,
    onEditProfile: () -> Unit,
) {
    val container = appContainer()
    val vm: UserProfileViewModel = viewModel(key = "user-$userId") {
        UserProfileViewModel(userId, container.profileRepository, container.feedRepository)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    val isMe = userId == me.id

    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    LaunchedEffect(s.gone) { if (s.gone) onBack() }
    // Is it their (public) birthday today?
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var birthday by remember { mutableStateOf<com.minicoy.connect.data.model.BirthdayPerson?>(null) }
    LaunchedEffect(userId) { birthday = runCatching { container.profileRepository.birthdaysToday().firstOrNull { it.id == userId } }.getOrNull() }

    Box(Modifier.fillMaxSize().islandPage()) {
        ProfileLayout(
            extraHeader = birthday?.let { b -> {
                item("birthday") {
                    BirthdayBanner(b, onWish = {
                        birthday = b.copy(wishedByMe = true, wishes = b.wishes + 1)
                        scope.launch {
                            try { container.profileRepository.wishBirthday(b.id); snackbar.showSnackbar("Wish sent") }
                            catch (e: Exception) { birthday = b; snackbar.showSnackbar(e.toUserMessage()) }
                        }
                    })
                }
            } },
            card = s.card,
            posts = s.posts,
            loading = s.loading,
            error = s.error,
            onRetry = vm::load,
            me = me,
            topBar = {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                    Text(
                        s.card?.username?.let { "@$it" } ?: "Profile",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (!isMe && s.card != null) Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, "More options") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Share profile") }, onClick = { menu = false; s.card?.let { shareProfile(context, it.username, it.fullName) } })
                            DropdownMenuItem(text = { Text("Report account") }, onClick = { menu = false; reporting = true })
                            DropdownMenuItem(text = { Text("Block") }, onClick = { menu = false; confirmBlock = true })
                        }
                    }
                }
            },
            actions = { card ->
                if (isMe) {
                    SecondaryButton("Edit profile", onEditProfile, Modifier.weight(1f))
                    SecondaryButton("Share profile", { shareProfile(context, card.username, card.fullName) }, Modifier.weight(1f))
                } else {
                    FollowButton(card, busy = s.following, onClick = vm::toggleFollow, modifier = Modifier.weight(1f))
                    val canMessage = card.allowMessages == "everyone" || card.followsMe
                    if (canMessage) SecondaryButton("Message", { onMessage(userId) }, Modifier.weight(1f))
                }
            },
            onFollowers = { onPeople(userId, "followers") },
            onFollowing = { onPeople(userId, "following") },
            onOpenPost = onOpenPost,
            onOpenUser = onOpenUser,
            onLike = vm::toggleLike,
            onSave = vm::toggleSave,
            onDelete = vm::deletePost,
            onReport = vm::reportPost,
            onLikers = onLikers,
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp))
    }

    if (reporting) ReportDialog(title = "Report this account", onDismiss = { reporting = false }, onReport = { reporting = false; vm.reportUser(it) })
    if (confirmBlock) AlertDialog(
        onDismissRequest = { confirmBlock = false },
        title = { Text("Block ${s.card?.fullName?.substringBefore(' ')?.ifBlank { null } ?: "this person"}?") },
        text = { Text("You'll stop following each other. You won't see their posts, comments, news, listings or messages, and they can't find or message you. They aren't told.") },
        confirmButton = { TextButton(onClick = { confirmBlock = false; vm.block() }) { Text("Block") } },
        dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text("Cancel") } },
    )
}

/**
 * Cover, avatar, name, @username, bio and counts, then the posts as a grid or a list.
 * One scrolling list, so the header scrolls away with the posts on small phones.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ProfileLayout(
    card: ProfileCard?,
    posts: List<FeedPost>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    me: Profile,
    topBar: @Composable () -> Unit,
    actions: @Composable RowScope.(ProfileCard) -> Unit,
    onFollowers: () -> Unit,
    onFollowing: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenUser: (String) -> Unit,
    onLike: (FeedPost) -> Unit,
    onSave: (FeedPost) -> Unit,
    onDelete: (FeedPost) -> Unit,
    onReport: (FeedPost, String) -> Unit,
    onLikers: (String) -> Unit,
    extraHeader: (LazyListScope.() -> Unit)? = null,
    onCreatePost: (() -> Unit)? = null,
) {
    var grid by rememberSaveable { mutableStateOf(true) }
    Column(Modifier.fillMaxSize()) {
        topBar()
        com.minicoy.connect.ui.components.PullToRefreshBox(
            isRefreshing = loading && card != null, onRefresh = onRetry, modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 112.dp)) {
            when {
                card == null && loading -> item("loading") { SkeletonCards(2, Modifier.padding(top = 8.dp)) }
                card == null -> item("error") {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        ErrorBanner(error ?: "This profile isn't available.")
                        SecondaryButton("Try again", onRetry)
                    }
                }
                else -> {
                    item("header") { ProfileHeader(card, onFollowers, onFollowing, actions) }
                    extraHeader?.invoke(this)
                    if (!card.canView) {
                        item("private") { PrivateNotice() }
                    } else {
                        item("switch") { LayoutSwitch(grid) { grid = it } }
                        if (posts.isEmpty()) item("empty") {
                            val mine = card.id == me.id
                            com.minicoy.connect.ui.components.EmptyState(
                                if (mine) "Your first post" else "No posts yet",
                                if (mine) "Share a moment from the island: a catch, a celebration, a sunset." else "When ${card.fullName.substringBefore(' ')} posts, it'll show here.",
                                ctaLabel = if (mine && onCreatePost != null) "Create a post" else null,
                                onCta = { onCreatePost?.invoke() },
                            )
                        } else if (grid) {
                            items(posts.chunked(3), key = { row -> "row-" + row.first().id }) { row ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    row.forEach { p -> PostTile(p, Modifier.weight(1f)) { onOpenPost(p.id) } }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                                Spacer(Modifier.height(2.dp))
                            }
                        } else {
                            items(posts, key = { it.id }) { p ->
                                PostCard(
                                    post = p,
                                    canDelete = p.authorId == me.id || me.isStaff,
                                    onOpen = { onOpenPost(p.id) },
                                    onLike = { onLike(p) },
                                    onDelete = { onDelete(p) },
                                    onReport = { onReport(p, it) },
                                    onAuthor = { if (it != card.id) onOpenUser(it) },
                                    onSave = { onSave(p) },
                                    onLikers = { onLikers(p.id) },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ProfileHeader(
    card: ProfileCard,
    onFollowers: () -> Unit,
    onFollowing: () -> Unit,
    actions: @Composable RowScope.(ProfileCard) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Column {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            // Cover: the person's photo, or a calm lagoon wash.
            Box(
                Modifier.fillMaxWidth().aspectRatio(3f).clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(primary.copy(alpha = 0.55f), MaterialTheme.colorScheme.primaryContainer))),
            ) {
                val vt = com.minicoy.connect.ui.theme.VillageThemes.of(card.village)
                if (card.coverUrl != null) AsyncImage(card.coverUrl, "Cover photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                // No cover photo: the person's village colours and emblem, gently moving.
                else if (vt != null) com.minicoy.connect.ui.theme.VillageBackdrop(vt, Modifier.fillMaxSize(), emblemSize = 96.dp, corner = 24.dp)
            }
            Box(
                Modifier.align(Alignment.BottomStart).offset(x = 16.dp, y = 44.dp)
                    .border(4.dp, MaterialTheme.colorScheme.background, CircleShape),
            ) { Avatar(card.avatarUrl, card.fullName, 88.dp) }
        }
        Spacer(Modifier.height(52.dp))
        Column(Modifier.padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(card.fullName.ifBlank { "Islander" }, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (card.isPrivate) {
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Rounded.Lock, "Private account", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
            card.username?.let {
                Text("@$it", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                card.village?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Place, null, tint = primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, color = primary)
                    }
                }
                joinedLabel(card.createdAt)?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (card.followsMe) Text(
                    "Follows you",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            if (!card.bio.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(card.bio, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).padding(vertical = 4.dp),
            ) {
                Stat(card.postsCount, "Posts", Modifier.weight(1f), null)
                Stat(card.followersCount, "Followers", Modifier.weight(1f), onFollowers.takeIf { card.canView })
                Stat(card.followingCount, "Following", Modifier.weight(1f), onFollowing.takeIf { card.canView })
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { actions(card) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Stat(value: Long, label: String, modifier: Modifier, onClick: (() -> Unit)?) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(enabled = onClick != null) { onClick?.invoke() }.padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(value, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "stat") { v ->
            Text(compactCount(v), style = MaterialTheme.typography.titleLarge)
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun FollowButton(card: ProfileCard, busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = when {
        card.following -> "Following"
        card.requested -> "Requested"
        card.followsMe -> "Follow back"
        else -> "Follow"
    }
    if (card.myStatus == null) {
        Button(
            onClick = onClick, enabled = !busy, modifier = modifier.heightIn(min = 48.dp).pressScale(),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        ) { Text(label, style = MaterialTheme.typography.labelLarge) }
    } else {
        OutlinedButton(
            onClick = onClick, enabled = !busy, modifier = modifier.heightIn(min = 48.dp).pressScale(),
            shape = RoundedCornerShape(16.dp),
        ) { Text(label, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun LayoutSwitch(grid: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        listOf(true to Icons.Rounded.GridView, false to Icons.AutoMirrored.Rounded.ViewList).forEach { (isGrid, icon) ->
            val selected = grid == isGrid
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onChange(isGrid) }.padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    icon, if (isGrid) "Show as grid" else "Show as list",
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth(0.5f).height(2.dp)
                        .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background, CircleShape),
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** A square in the profile grid: the photo, or the first lines of a text post. */
@Composable
fun PostTile(post: FeedPost, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
            .clickable(onClickLabel = "Open post", onClick = onClick),
    ) {
        if (post.imageUrl != null) {
            AsyncImage(post.imageUrl, "Photo post", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                post.body, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 5, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}

@Composable
private fun PrivateNotice() {
    Column(
        Modifier.fillMaxWidth().padding(24.dp).islandCard().background(MaterialTheme.colorScheme.surface).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(56.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary) }
        Text("This account is private", style = MaterialTheme.typography.titleMedium)
        Text(
            "Follow to see their posts. They'll get your request.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
}

// ---------------------------------------------------------------------------------- helpers

fun compactCount(n: Long): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0).replace(".0M", "M")
    n >= 10_000 -> "${n / 1000}K"
    n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1000.0).replace(".0K", "K")
    else -> n.toString()
}

private fun joinedLabel(createdAt: String?): String? = try {
    createdAt?.let { "Joined " + OffsetDateTime.parse(it).format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)) }
} catch (_: Exception) { null }

/** No public web address yet, so a profile is shared as its @username. */
fun shareProfile(context: Context, username: String?, name: String) {
    val who = username?.let { "@$it" } ?: name
    val text = "Find $who on Minicoy Connect, the app for Maliku islanders. Search for $who in the app."
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Share profile"))
}


/** On someone's birthday: a cheerful banner under their profile header with a Wish button. */
@Composable
fun BirthdayBanner(b: com.minicoy.connect.data.model.BirthdayPerson, onWish: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f), MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f))))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(androidx.compose.material.icons.Icons.Rounded.Cake, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (b.isMe) "Happy birthday to you!" else "It's ${b.fullName.substringBefore(' ')}'s birthday today", style = MaterialTheme.typography.titleMedium)
            Text(if (b.wishes > 0) "${b.wishes} wish${if (b.wishes == 1) "" else "es"} so far" else "Be the first to wish", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!b.isMe) com.minicoy.connect.ui.components.Button(onClick = onWish, enabled = !b.wishedByMe, shape = RoundedCornerShape(18.dp)) {
            Text(if (b.wishedByMe) "Wished" else "Wish")
        }
    }
}
