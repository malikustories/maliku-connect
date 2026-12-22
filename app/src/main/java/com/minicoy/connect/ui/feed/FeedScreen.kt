package com.minicoy.connect.ui.feed

import androidx.compose.foundation.layout.Row
import com.minicoy.connect.ui.components.IslandFab
import com.minicoy.connect.ui.components.IslandChip
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.ThemeToggle
import com.minicoy.connect.ui.motion.KineticText
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.motion.revealOnce
import com.minicoy.connect.ui.motion.rememberRevealTracker
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.motion.WaveHeader
import com.minicoy.connect.ui.components.OfflineBanner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minicoy.connect.data.Villages
import com.minicoy.connect.data.model.FeedPost
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.TabScaffold
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    vm: FeedViewModel,
    me: Profile,
    onCompose: () -> Unit,
    onOpenPost: (FeedPost) -> Unit,
    weather: @Composable () -> Unit = {},
    onOpenUser: (String) -> Unit = {},
    onLikers: (String) -> Unit = {},
    onSearchPeople: () -> Unit = {},
    onChats: () -> Unit = {},
    onShareNews: () -> Unit = {},
    onCreateOther: (String) -> Unit = {},
    extras: @Composable () -> Unit = {},
) {
    val reveal = rememberRevealTracker()
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    LaunchedEffect(s.message) {
        s.message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    // Load the next page when within 5 items of the end.
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 5
        }.distinctUntilChanged().filter { it }.collect { vm.loadMore() }
    }

    val scrolledDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header") {
                    Column {
                        Spacer(Modifier.height(20.dp))
                        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            KineticText("Maliku today", MaterialTheme.typography.headlineSmall, MaterialTheme.colorScheme.onBackground, Modifier.weight(1f))
                            com.minicoy.connect.ui.components.IconButton(onClick = onSearchPeople) {
                                androidx.compose.material3.Icon(Icons.Rounded.PersonSearch, "Find people", tint = MaterialTheme.colorScheme.onBackground)
                            }
                            com.minicoy.connect.ui.components.IconButton(onClick = onChats) {
                                androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.Send, "Messages", tint = MaterialTheme.colorScheme.onBackground)
                            }
                            // One tap to make anything: post, news, and (Phase 2) listings, polls, catch.
                            com.minicoy.connect.ui.feed.CreateButton(onPost = onCompose, onNews = onShareNews, onOther = onCreateOther)
                        }
                        Spacer(Modifier.height(16.dp))
                        weather()
                        Spacer(Modifier.height(20.dp))
                        extras()
                        VillagePickerButton(selected = s.village, onSelect = vm::setVillage)
                        com.minicoy.connect.ui.theme.VillageThemes.of(s.village)?.let { vt ->
                            Spacer(Modifier.height(12.dp))
                            com.minicoy.connect.ui.theme.VillageBackdrop(
                                vt, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(96.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)),
                                emblemSize = 84.dp,
                            ) {
                                Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 24.dp)) {
                                    Text(vt.village, style = MaterialTheme.typography.titleLarge, color = vt.onGradient)
                                    Text("Posts from this village", style = MaterialTheme.typography.bodySmall, color = vt.onGradient.copy(alpha = 0.8f))
                                }
                            }
                        }
                    }
                }

                if (s.error != null && s.posts.isNotEmpty()) item(key = "offline") { OfflineBanner() }
                when {
                    s.initialLoading -> item(key = "loading") { SkeletonCards(3) }
                    s.error != null && s.posts.isEmpty() -> item(key = "error") {
                        Column(Modifier.padding(horizontal = 24.dp)) {
                            ErrorBanner(s.error)
                            Spacer(Modifier.height(16.dp))
                            com.minicoy.connect.ui.components.SecondaryButton("Try again", vm::retry)
                        }
                    }
                    s.posts.isEmpty() -> item(key = "empty") {
                        Box(Modifier.fillMaxWidth().height(360.dp)) {
                            TabScaffold(
                                title = "",
                                icon = LineIcons.Home,
                                motion = IconMotion.Settle,
                                emptyTitle = if (s.village == null) "The island is quiet" else "Nothing from ${s.village} yet",
                                emptyBody = "Be the first to share what's happening: a catch, a celebration, a sunset.",
                                ctaLabel = "Share a post",
                                onCta = onCompose,
                            )
                        }
                    }
                    else -> {
                        items(s.posts, key = { it.id }) { post ->
                            PostCard(
                                post = post,
                                canDelete = post.authorId == me.id || me.isStaff,
                                onOpen = { onOpenPost(post) },
                                onLike = { vm.toggleLike(post) },
                                onDelete = { vm.delete(post) },
                                onReport = { vm.report(post, it) },
                                onBlock = if (post.authorId != me.id) ({ vm.block(post) }) else null,
                                onAuthor = onOpenUser,
                                onSave = { vm.toggleSave(post) },
                                onLikers = { onLikers(post.id) },
                                modifier = Modifier.padding(horizontal = 16.dp).animateItem().revealOnce(reveal, post.id).pressScale(0.98f),
                            )
                        }
                        item(key = "footer") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                when {
                                    s.loadingMore -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                    s.endReached -> Text(
                                        "You're all caught up",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        IslandFab("New post", Icons.Rounded.Add, onCompose, expanded = !scrolledDown, visible = true)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
    }
}

@Composable
private fun VillageFilter(selected: String?, onSelect: (String?) -> Unit) {
    val options = listOf<String?>(null) + Villages.all
    LazyRow(
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options, key = { it ?: "all" }) { village ->
            IslandChip(
                label = village ?: "All villages",
                selected = village == selected,
                onClick = { onSelect(village) },
            )
        }
    }
}

