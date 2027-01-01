package com.minicoy.connect.ui.directory

import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.components.IslandFab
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import com.minicoy.connect.ui.components.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minicoy.connect.data.model.DirectoryEntry
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.components.TabScaffold

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectoryScreen(
    vm: DirectoryViewModel,
    myId: String,
    onOpen: (DirectoryEntry) -> Unit,
    onAdd: () -> Unit,
    marketTop: @Composable () -> Unit = {},
) {
    val reveal = rememberRevealTracker()
    // Three category tiles per row on tablets and in landscape, two on phones.
    val gridColumns = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600) 3 else 2
    val s by vm.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val results = remember(s.entries, s.query, s.category) { s.results }
    val mine = remember(s.entries, myId) { s.entries.filter { it.ownerId == myId } }
    val open: (DirectoryEntry) -> Unit = { vm.rememberSearch(); onOpen(it) }

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header") {
                    Spacer(Modifier.height(16.dp))
                    WaveHeader(com.minicoy.connect.ui.design.designWord("market_title", "Market"), subtitle = com.minicoy.connect.ui.design.designWord("market_text", "Shops, services and people on Maliku"), thing = com.minicoy.connect.ui.three.Thing.Shop)
                    Spacer(Modifier.height(16.dp))
                    marketTop()
                    Column(Modifier.padding(horizontal = 24.dp)) {
                        Spacer(Modifier.height(12.dp))
                        Text("Services and people", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        SearchField(
                            value = s.query,
                            onValueChange = vm::onQuery,
                            onClear = vm::clearQuery,
                            onSearch = { vm.rememberSearch(); focus.clearFocus() },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }

                if (s.error != null && s.entries.isNotEmpty()) item(key = "offline") { OfflineBanner() }
                when {
                    s.loading -> item(key = "loading") {
                        SkeletonCards(3)
                    }

                    s.error != null && s.entries.isEmpty() -> item(key = "error") {
                        Column(Modifier.padding(horizontal = 24.dp)) {
                            ErrorBanner(s.error)
                            Spacer(Modifier.height(16.dp))
                            SecondaryButton("Try again", vm::retry)
                        }
                    }

                    s.isHome -> {
                        if (s.recent.isNotEmpty()) item(key = "recent") {
                            RecentSearchesRow(s.recent, onPick = vm::onQuery, onClear = vm::clearRecent)
                        }
                        if (mine.isNotEmpty()) {
                            item(key = "mine-title") { SectionTitle("Your listings") }
                            items(mine, key = { "m-" + it.id }) {
                                EntryCard(it, onClick = { onOpen(it) }, modifier = Modifier.padding(horizontal = 16.dp).revealOnce(reveal, it.id).pressScale())
                            }
                        }
                        item(key = "browse-title") { SectionTitle("Browse") }
                        val rows = DirectoryCategory.entries.chunked(gridColumns)
                        items(rows, key = { "row-" + it.first().key }) { pair ->
                            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEach { cat ->
                                    CategoryTile(cat, s.counts[cat.key] ?: 0, onClick = { vm.setCategory(cat) }, modifier = Modifier.weight(1f))
                                }
                                repeat(gridColumns - pair.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (s.entries.isEmpty()) {
                            item(key = "empty") {
                                Box(Modifier.fillMaxWidth().height(360.dp)) {
                                    TabScaffold(
                                        title = "",
                                        icon = Icons.Rounded.Storefront,
                                        motion = IconMotion.Awning,
                                        emptyTitle = "The directory is just starting",
                                        emptyBody = "Do you fish, run a shop, drive a boat or fix things? List yourself so islanders can call you.",
                                        ctaLabel = "List my service",
                                        onCta = onAdd,
                                    )
                                }
                            }
                        } else {
                            item(key = "new-title") { SectionTitle("Recently added") }
                            items(s.newest, key = { "n-" + it.id }) {
                                EntryCard(it, onClick = { onOpen(it) }, modifier = Modifier.padding(horizontal = 16.dp).revealOnce(reveal, it.id).pressScale())
                            }
                        }
                    }

                    else -> {
                        s.category?.let { cat ->
                            item(key = "cat-header") {
                                Row(
                                    Modifier.padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(onClick = { vm.setCategory(null) }) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "All categories")
                                    }
                                    CategoryIcon(cat, 32.dp)
                                    Spacer(Modifier.size(12.dp))
                                    Text(cat.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                                    Text(
                                        "${results.size}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 8.dp),
                                    )
                                }
                            }
                        }
                        if (s.query.isNotBlank() && s.category == null) {
                            item(key = "count") {
                                SectionTitle(if (results.size == 1) "1 result" else "${results.size} results")
                            }
                        }
                        if (results.isEmpty()) {
                            item(key = "no-results") {
                                NoResults(
                                    query = s.query,
                                    category = s.category,
                                    onAdd = onAdd,
                                )
                            }
                        } else {
                            items(results, key = { "r-" + it.id }) {
                                EntryCard(it, onClick = { open(it) }, modifier = Modifier.padding(horizontal = 16.dp).revealOnce(reveal, "r-" + it.id).pressScale())
                            }
                        }
                    }
                }
            }
        }

        IslandFab("List my service", Icons.Rounded.Add, onAdd, visible = !s.loading && s.entries.isNotEmpty())
    }
}

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit, onClear: () -> Unit, onSearch: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(60)) },
        placeholder = { Text("Search fish, doctor, boat…") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") }
        },
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RecentSearchesRow(recent: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    Column {
        Row(Modifier.padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Recent searches",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear) { Text("Clear") }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(recent, key = { it }) { q ->
                Row(
                    Modifier.heightIn(min = 40.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { onPick(q) }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Text(q, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun NoResults(query: String, category: DirectoryCategory?, onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).background((category?.tone ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.10f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedIcon(category?.icon ?: Icons.Rounded.SearchOff, category?.motion ?: IconMotion.Float, category?.tone ?: MaterialTheme.colorScheme.primary, Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            when {
                query.isNotBlank() -> "Nothing matches \"${query.trim()}\""
                category != null -> "No ${category.label.lowercase()} listed yet"
                else -> "Nothing here yet"
            },
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Know someone who should be here? Ask them to list themselves, or add your own service.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        SecondaryButton("List my service", onAdd)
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
