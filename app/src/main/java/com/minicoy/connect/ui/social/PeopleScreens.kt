package com.minicoy.connect.ui.social

import com.minicoy.connect.ui.sea.islandPage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import com.minicoy.connect.ui.components.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.minicoy.connect.data.FeedRepository
import com.minicoy.connect.data.ProfileRepository
import com.minicoy.connect.data.model.ActivityItem
import com.minicoy.connect.data.model.FeedPost
import com.minicoy.connect.data.model.PersonRow
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.components.TopBarButton
import com.minicoy.connect.ui.components.timeAgo
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.motion.pressScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------- shared

@Composable
fun SubScreen(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().islandPage().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            trailing?.invoke()
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

@Composable
fun EmptyNote(
    title: String,
    body: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector = com.minicoy.connect.ui.motion.LineIcons.User,
    motion: com.minicoy.connect.ui.motion.IconMotion = com.minicoy.connect.ui.motion.IconMotion.Float,
) = com.minicoy.connect.ui.components.EmptyState(title, body, icon, motion)

/** One person in a list: tap opens their profile; the button follows or unfollows in place. */
@Composable
fun PersonListRow(
    person: PersonRow,
    myId: String,
    onOpen: () -> Unit,
    onFollow: (() -> Unit)?,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(person.avatarUrl, person.fullName, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(person.fullName.ifBlank { "Islander" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(person.username?.let { "@$it" }, person.village).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) trailing()
        else if (person.id != myId && onFollow != null) {
            val label = when (person.myStatus) { "accepted" -> "Following"; "pending" -> "Requested"; else -> "Follow" }
            if (person.myStatus == null) {
                Button(onClick = onFollow, shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(horizontal = 16.dp), modifier = Modifier.pressScale()) { Text(label) }
            } else {
                OutlinedButton(onClick = onFollow, shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(horizontal = 16.dp), modifier = Modifier.pressScale()) { Text(label) }
            }
        }
    }
}

/** Follow / unfollow from a list, updating that row only. */
private suspend fun toggleFollowRow(profiles: ProfileRepository, p: PersonRow): PersonRow =
    if (p.myStatus == null) p.copy(myStatus = profiles.follow(p.id))
    else { profiles.unfollow(p.id); p.copy(myStatus = null) }

// ---------------------------------------------------------------------------------- lists

/** Followers, following, or who liked a post. */
class PeopleListViewModel(
    private val kind: String,
    private val id: String,
    private val profiles: ProfileRepository,
    private val feed: FeedRepository,
) : ViewModel() {
    data class State(val people: List<PersonRow> = emptyList(), val loading: Boolean = true, val error: String? = null, val message: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val list = when (kind) {
                    "followers" -> profiles.followers(id)
                    "following" -> profiles.following(id)
                    else -> {
                        // Likers come without my follow status: fill it from my following list.
                        val mine = runCatching { profiles.following(feed.myId).associate { it.id to "accepted" } }.getOrDefault(emptyMap())
                        feed.likers(id).map { it.copy(myStatus = mine[it.id]) }
                    }
                }
                _state.update { it.copy(people = list) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun toggle(p: PersonRow) {
        viewModelScope.launch {
            try {
                val updated = toggleFollowRow(profiles, p)
                _state.update { s -> s.copy(people = s.people.map { if (it.id == p.id) updated else it }) }
            } catch (e: Exception) { _state.update { it.copy(message = e.toUserMessage()) } }
        }
    }

    fun removeFollower(p: PersonRow) {
        viewModelScope.launch {
            try {
                profiles.removeFollower(p.id)
                _state.update { s -> s.copy(people = s.people.filterNot { it.id == p.id }, message = "Removed. They aren't told.") }
            } catch (e: Exception) { _state.update { it.copy(message = e.toUserMessage()) } }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

@Composable
fun PeopleListScreen(kind: String, id: String, myId: String, onBack: () -> Unit, onOpenUser: (String) -> Unit) {
    val container = appContainer()
    val vm: PeopleListViewModel = viewModel(key = "people-$kind-$id") {
        PeopleListViewModel(kind, id, container.profileRepository, container.feedRepository)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    val title = when (kind) { "followers" -> "Followers"; "following" -> "Following"; else -> "Likes" }

    SubScreen(title, onBack) {
        PullToRefreshBox(isRefreshing = s.loading && s.people.isNotEmpty(), onRefresh = vm::load, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                when {
                    s.loading && s.people.isEmpty() -> item { SkeletonCards(3, Modifier.padding(top = 8.dp)) }
                    s.error != null && s.people.isEmpty() -> item { Column(Modifier.padding(24.dp)) { ErrorBanner(s.error) } }
                    s.people.isEmpty() -> item {
                        EmptyNote(
                            when (kind) { "followers" -> "No followers yet"; "following" -> "Not following anyone yet"; else -> "No likes yet" },
                            if (kind == "likes") "Be the first to like it." else "Find neighbours with Find people in the Profile menu.",
                        )
                    }
                    else -> items(s.people, key = { it.id }) { p ->
                        PersonListRow(
                            p, myId,
                            onOpen = { onOpenUser(p.id) },
                            onFollow = { vm.toggle(p) },
                            trailing = if (kind == "followers" && id == myId) ({
                                OutlinedButton(onClick = { vm.removeFollower(p) }, shape = RoundedCornerShape(18.dp)) { Text("Remove") }
                            }) else null,
                        )
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }
}

// ---------------------------------------------------------------------------------- search

class PeopleSearchViewModel(private val profiles: ProfileRepository) : ViewModel() {
    data class State(val query: String = "", val results: List<PersonRow> = emptyList(), val searching: Boolean = false, val error: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    fun onQuery(q: String) {
        _state.update { it.copy(query = q, error = null) }
        job?.cancel()
        if (q.isBlank()) { _state.update { it.copy(results = emptyList(), searching = false) }; return }
        job = viewModelScope.launch {
            delay(300)
            _state.update { it.copy(searching = true) }
            try {
                val r = profiles.search(q)
                _state.update { if (it.query == q) it.copy(results = r) else it }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(searching = false) }
            }
        }
    }

    fun toggle(p: PersonRow) {
        viewModelScope.launch {
            try {
                val updated = toggleFollowRow(profiles, p)
                _state.update { s -> s.copy(results = s.results.map { if (it.id == p.id) updated else it }) }
            } catch (e: Exception) { _state.update { it.copy(error = e.toUserMessage()) } }
        }
    }
}

@Composable
fun PeopleSearchScreen(myId: String, onBack: () -> Unit, onOpenUser: (String) -> Unit) {
    val container = appContainer()
    val vm: PeopleSearchViewModel = viewModel { PeopleSearchViewModel(container.profileRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    SubScreen("Find people", onBack) {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = s.query,
                onValueChange = vm::onQuery,
                placeholder = { Text("Search by name") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    when {
                        s.searching -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        s.query.isNotEmpty() -> IconButton(onClick = { vm.onQuery("") }) { Icon(Icons.Rounded.Close, "Clear") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
            )
            if (s.error != null) Box(Modifier.padding(16.dp)) { ErrorBanner(s.error) }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
                when {
                    s.query.isBlank() -> item {
                        EmptyNote("Find islanders", "Search by name. People who blocked you won't appear.")
                    }
                    s.results.isEmpty() && !s.searching -> item {
                        if (s.query.trim().trimStart('@').length < 3) EmptyNote("Keep typing", "Use at least 3 letters of the name or username.")
                        else EmptyNote("No one found", "Check the spelling, or try part of the name.")
                    }
                    else -> items(s.results, key = { it.id }) { p ->
                        PersonListRow(p, myId, onOpen = { onOpenUser(p.id) }, onFollow = { vm.toggle(p) })
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------- requests

class FollowRequestsViewModel(private val profiles: ProfileRepository) : ViewModel() {
    data class State(val requests: List<PersonRow> = emptyList(), val loading: Boolean = true, val error: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val r = profiles.followRequests().map { PersonRow(it.id, it.fullName, it.username, it.avatarUrl, it.village) }
                _state.update { it.copy(requests = r) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun respond(p: PersonRow, accept: Boolean) {
        _state.update { s -> s.copy(requests = s.requests.filterNot { it.id == p.id }) }
        viewModelScope.launch {
            try { profiles.respond(p.id, accept) } catch (e: Exception) {
                _state.update { s -> s.copy(requests = listOf(p) + s.requests, error = e.toUserMessage()) }
            }
        }
    }
}

@Composable
fun FollowRequestsScreen(myId: String, onBack: () -> Unit, onOpenUser: (String) -> Unit) {
    val container = appContainer()
    val vm: FollowRequestsViewModel = viewModel { FollowRequestsViewModel(container.profileRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    SubScreen("Follow requests", onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (s.error != null) item { Box(Modifier.padding(16.dp)) { ErrorBanner(s.error) } }
            when {
                s.loading && s.requests.isEmpty() -> item { SkeletonCards(2, Modifier.padding(top = 8.dp)) }
                s.requests.isEmpty() -> item { EmptyNote("No requests", "When someone asks to follow your private account, they'll appear here.") }
                else -> items(s.requests, key = { it.id }) { p ->
                    PersonListRow(p, myId, onOpen = { onOpenUser(p.id) }, onFollow = null, trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.respond(p, true) }, shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Accept") }
                            OutlinedButton(onClick = { vm.respond(p, false) }, shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Decline") }
                        }
                    })
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------- activity

class ActivityViewModel(private val profiles: ProfileRepository) : ViewModel() {
    data class State(val items: List<ActivityItem> = emptyList(), val loading: Boolean = true, val error: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try { _state.update { it.copy(items = profiles.activity()) } }
            catch (e: Exception) { _state.update { it.copy(error = e.toUserMessage()) } }
            finally { _state.update { it.copy(loading = false) } }
        }
    }

    fun respond(item: ActivityItem, accept: Boolean) {
        viewModelScope.launch {
            try {
                profiles.respond(item.actorId, accept)
                load()
            } catch (e: Exception) { _state.update { it.copy(error = e.toUserMessage()) } }
        }
    }
}

@Composable
fun ActivityScreen(onBack: () -> Unit, onOpenPost: (String) -> Unit, onOpenUser: (String) -> Unit) {
    val container = appContainer()
    val vm: ActivityViewModel = viewModel { ActivityViewModel(container.profileRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    SubScreen("Activity", onBack) {
        PullToRefreshBox(isRefreshing = s.loading && s.items.isNotEmpty(), onRefresh = vm::load, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                if (s.error != null) item { Box(Modifier.padding(16.dp)) { ErrorBanner(s.error) } }
                when {
                    s.loading && s.items.isEmpty() -> item { SkeletonCards(3, Modifier.padding(top = 8.dp)) }
                    s.items.isEmpty() -> item { EmptyNote("Nothing yet", "Likes, comments, replies and new followers from the last 60 days show up here.") }
                    else -> items(s.items, key = { "${it.kind}-${it.actorId}-${it.commentId ?: it.postId}-${it.createdAt}" }) { a ->
                        ActivityRow(
                            a,
                            onOpen = { if (a.postId != null) onOpenPost(a.postId) else onOpenUser(a.actorId) },
                            onActor = { onOpenUser(a.actorId) },
                            onRespond = { accept -> vm.respond(a, accept) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityRow(a: ActivityItem, onOpen: () -> Unit, onActor: () -> Unit, onRespond: (Boolean) -> Unit) {
    val who = a.actorUsername?.let { "@$it" } ?: a.actorName.ifBlank { "Someone" }
    val what = when (a.kind) {
        "like" -> "liked your post"
        "comment" -> "commented: ${a.snippet.orEmpty()}"
        "reply" -> "replied: ${a.snippet.orEmpty()}"
        "comment_like" -> "liked your comment: ${a.snippet.orEmpty()}"
        "follow" -> "started following you"
        "follow_request" -> "asked to follow you"
        else -> ""
    }
    val badge = when (a.kind) {
        "like", "comment_like" -> Icons.Rounded.Favorite
        "follow", "follow_request" -> Icons.Rounded.PersonAdd
        else -> Icons.Rounded.ChatBubble
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.clip(CircleShape).clickable(onClick = onActor)) {
            Avatar(a.actorAvatar, a.actorName, 44.dp)
            Box(
                Modifier.align(Alignment.BottomEnd).size(20.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(badge, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "$who $what",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(timeAgo(a.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (a.kind == "follow_request") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { onRespond(true) }, shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Accept") }
                IconButton(onClick = { onRespond(false) }) { Icon(Icons.Rounded.Close, "Decline") }
            }
        } else if (a.postImage != null) {
            Spacer(Modifier.width(8.dp))
            AsyncImage(a.postImage, null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
        }
    }
}

// ---------------------------------------------------------------------------------- saved

class SavedPostsViewModel(private val feed: FeedRepository) : ViewModel() {
    data class State(val posts: List<FeedPost> = emptyList(), val loading: Boolean = true, val error: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            feed.changes.collect { c ->
                when (c) {
                    is com.minicoy.connect.data.FeedChange.Updated ->
                        if (!c.post.savedByMe) _state.update { s -> s.copy(posts = s.posts.filterNot { it.id == c.post.id }) }
                        else _state.update { s -> s.copy(posts = s.posts.map { if (it.id == c.post.id) c.post else it }) }
                    is com.minicoy.connect.data.FeedChange.Deleted -> _state.update { s -> s.copy(posts = s.posts.filterNot { it.id == c.postId }) }
                    else -> Unit
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try { _state.update { it.copy(posts = feed.savedPosts()) } }
            catch (e: Exception) { _state.update { it.copy(error = e.toUserMessage()) } }
            finally { _state.update { it.copy(loading = false) } }
        }
    }
}

@Composable
fun SavedPostsScreen(onBack: () -> Unit, onOpenPost: (String) -> Unit) {
    val container = appContainer()
    val vm: SavedPostsViewModel = viewModel { SavedPostsViewModel(container.feedRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    SubScreen("Saved", onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Text(
                    "Only you can see what you've saved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            if (s.error != null) item { Column(Modifier.padding(16.dp)) { ErrorBanner(s.error); Spacer(Modifier.size(12.dp)); SecondaryButton("Try again", vm::load) } }
            when {
                s.loading && s.posts.isEmpty() -> item { SkeletonCards(2) }
                s.posts.isEmpty() -> item { EmptyNote("Nothing saved yet", "Tap the bookmark on any post to keep it here.") }
                else -> items(s.posts.chunked(3), key = { it.first().id }) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { p -> PostTile(p, Modifier.weight(1f)) { onOpenPost(p.id) } }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.size(2.dp))
                }
            }
        }
    }
}
