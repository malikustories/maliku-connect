package com.minicoy.connect.ui.news

import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.components.IslandFab
import com.minicoy.connect.ui.components.IslandChip
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.motion.AnimatedIcon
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
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minicoy.connect.data.model.Announcement
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.components.TabScaffold
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(
    vm: NewsViewModel,
    isStaff: Boolean,
    onOpen: (Announcement) -> Unit,
    onCreate: () -> Unit,
    islandTop: @Composable () -> Unit = {},
) {
    val reveal = rememberRevealTracker()
    val s by vm.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 4
        }.distinctUntilChanged().filter { it }.collect { vm.loadMore() }
    }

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
                        Spacer(Modifier.height(16.dp))
                        WaveHeader(com.minicoy.connect.ui.design.designWord("island_title", "Island"), subtitle = com.minicoy.connect.ui.design.designWord("island_text", "News, events, ship times and notices"))
                        Spacer(Modifier.height(16.dp))
                        islandTop()
                        Spacer(Modifier.height(20.dp))
                        Text("News", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, bottom = 12.dp))
                        CategoryFilter(s.category, vm::setCategory)
                    }
                }

                if (s.error != null && !s.isEmpty) item(key = "offline") { OfflineBanner() }
                when {
                    s.initialLoading -> item(key = "loading") {
                        SkeletonCards(3, withAvatar = false)
                    }
                    s.error != null && s.isEmpty -> item(key = "error") {
                        Column(Modifier.padding(horizontal = 24.dp)) {
                            ErrorBanner(s.error)
                            Spacer(Modifier.height(16.dp))
                            SecondaryButton("Try again", vm::retry)
                        }
                    }
                    s.isEmpty -> item(key = "empty") {
                        Box(Modifier.fillMaxWidth().height(440.dp)) {
                            TabScaffold(
                                title = "",
                                icon = s.category?.icon ?: Icons.Rounded.Campaign,
                                motion = s.category?.motion ?: IconMotion.Megaphone,
                                accent = s.category?.tone ?: MaterialTheme.colorScheme.primary,
                                emptyTitle = if (s.category == null) "No notices yet" else "No ${s.category!!.label.lowercase()} notices",
                                emptyBody = "Seen a ship time, a power cut or an Eid date? Share it so the whole island knows.",
                                ctaLabel = "Share news",
                                onCta = onCreate,
                            )
                        }
                    }
                    else -> {
                        if (s.showUpcoming && s.upcoming.isNotEmpty()) {
                            item(key = "upcoming") {
                                Column {
                                    SectionTitle("Coming up")
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(s.upcoming, key = { "u-" + it.id }) { EventChipCard(it) { onOpen(it) } }
                                    }
                                }
                            }
                        }
                        if (s.pinned.isNotEmpty()) {
                            item(key = "pinned-title") { SectionTitle("Pinned") }
                            items(s.pinned, key = { "p-" + it.id }) {
                                AnnouncementCard(it, onClick = { onOpen(it) }, modifier = Modifier.padding(horizontal = 16.dp).revealOnce(reveal, "p-" + it.id).pressScale())
                            }
                        }
                        if (s.latest.isNotEmpty()) {
                            item(key = "latest-title") { SectionTitle("Latest") }
                            items(s.latest, key = { "l-" + it.id }) {
                                AnnouncementCard(it, onClick = { onOpen(it) }, modifier = Modifier.padding(horizontal = 16.dp).revealOnce(reveal, "l-" + it.id).pressScale())
                            }
                        }
                        item(key = "footer") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                if (s.loadingMore) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                }
            }
        }

        IslandFab("Share news", Icons.Rounded.Add, onCreate, visible = !s.isEmpty)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
    )
}

/** All categories visible at once, wrapping onto a second row on narrow phones (no sideways scrolling). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CategoryFilter(selected: NewsCategory?, onSelect: (NewsCategory?) -> Unit) {
    val options = listOf<NewsCategory?>(null) + NewsCategory.entries
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { cat ->
            IslandChip(
                label = cat?.label ?: "All",
                selected = cat == selected,
                onClick = { onSelect(cat) },
                icon = cat?.icon,
                motion = cat?.motion ?: IconMotion.None,
                accent = cat?.tone ?: MaterialTheme.colorScheme.secondary,
            )
        }
    }
}
