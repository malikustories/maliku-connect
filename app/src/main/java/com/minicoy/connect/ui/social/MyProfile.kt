package com.minicoy.connect.ui.social

import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import com.minicoy.connect.ui.components.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.motion.ThemeToggle

enum class ProfileMenu { Settings, Privacy, Saved, Activity, Requests, FindPeople, Moderation, Help, LogOut, MyOrders, MyBusiness }

/**
 * My own profile as others see it (no email, no role badge), plus the ☰ menu for private things:
 * settings, saved posts, activity, follow requests, moderation (staff only) and log out.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyProfileTab(
    profile: Profile,
    onEdit: () -> Unit,
    onMenu: (ProfileMenu) -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenUser: (String) -> Unit,
    onPeople: (userId: String, kind: String) -> Unit,
    onLikers: (String) -> Unit,
    onCreatePost: () -> Unit = {},
) {
    val container = appContainer()
    val vm: UserProfileViewModel = viewModel(key = "me-${profile.id}") {
        UserProfileViewModel(profile.id, container.profileRepository, container.feedRepository, container.offlineCache)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }

    // Edited name/photo/username/privacy: re-read the card so counts and header match.
    LaunchedEffect(profile) { vm.load() }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    Box(Modifier.fillMaxSize()) {
        ProfileLayout(
            card = s.card,
            posts = s.posts,
            loading = s.loading,
            error = s.error,
            onRetry = vm::load,
            me = profile,
            onCreatePost = onCreatePost,
            topBar = {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (profile.isPrivate) {
                        Icon(Icons.Rounded.Lock, "Private account", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        profile.username?.let { "@$it" } ?: profile.fullName,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    ThemeToggle(compact = true)
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.Menu, "Menu") }
                }
            },
            actions = { card ->
                SecondaryButton("Edit profile", onEdit, Modifier.weight(1f))
                SecondaryButton("Share profile", { shareProfile(context, card.username, card.fullName) }, Modifier.weight(1f))
            },
            onFollowers = { onPeople(profile.id, "followers") },
            onFollowing = { onPeople(profile.id, "following") },
            onOpenPost = onOpenPost,
            onOpenUser = onOpenUser,
            onLike = vm::toggleLike,
            onSave = vm::toggleSave,
            onDelete = vm::deletePost,
            onReport = vm::reportPost,
            onLikers = onLikers,
            extraHeader = {
                if (s.error != null) item("offline") { com.minicoy.connect.ui.components.OfflineBanner(Modifier.padding(top = 8.dp)) }
                if (profile.avatarUrl == null && !profile.suspended) item("photo") {
                    // A gentle nudge: faces make the island feel like the island.
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                            .clickable(onClick = onEdit)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Add a profile photo", style = MaterialTheme.typography.titleSmall)
                            Text("Neighbours recognise you faster.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (profile.suspended) item("suspended") {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                            .padding(16.dp),
                    ) {
                        Text("Your account is suspended", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        Text(
                            "A moderator paused your posting after reports. You can still read. Please contact an island moderator to sort it out.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp))
    }

    if (menuOpen) {
        ModalBottomSheet(onDismissRequest = { menuOpen = false }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
                val go: (ProfileMenu) -> Unit = { item -> menuOpen = false; onMenu(item) }
                MenuRow(Icons.Rounded.Settings, "Settings and privacy", "Account, privacy, appearance, blocked people") { go(ProfileMenu.Settings) }
                MenuRow(Icons.Rounded.FavoriteBorder, "Activity", "Likes, comments and new followers") { go(ProfileMenu.Activity) }
                MenuRow(Icons.Rounded.BookmarkBorder, "Saved", "Posts you bookmarked, only you can see them") { go(ProfileMenu.Saved) }
                if (profile.isPrivate) MenuRow(Icons.Rounded.PersonAdd, "Follow requests", "People asking to follow you") { go(ProfileMenu.Requests) }
                MenuRow(Icons.Rounded.ShoppingBag, "My orders", "Food you've ordered for pickup") { go(ProfileMenu.MyOrders) }
                MenuRow(Icons.Rounded.Storefront, "My business", "Your restaurant or shop, orders and offers") { go(ProfileMenu.MyBusiness) }
                MenuRow(Icons.Rounded.PersonSearch, "Find people", "Search by name or @username") { go(ProfileMenu.FindPeople) }
                if (profile.isStaff) MenuRow(Icons.Rounded.Shield, "Moderation", "Reports, suspensions${if (profile.isAdmin) " and team roles" else ""}") { go(ProfileMenu.Moderation) }
                MenuRow(Icons.AutoMirrored.Rounded.HelpOutline, "Help", "Community guidelines and how things work") { go(ProfileMenu.Help) }
                MenuRow(Icons.AutoMirrored.Rounded.Logout, "Log out", null, danger = true) { menuOpen = false; confirmSignOut = true }
            }
        }
    }

    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text("Log out?") },
        text = { Text("You can log back in any time with your email and password.") },
        confirmButton = { TextButton(onClick = { confirmSignOut = false; onMenu(ProfileMenu.LogOut) }) { Text("Log out") } },
        dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
    )
}

@Composable
fun MenuRow(icon: ImageVector, title: String, subtitle: String?, danger: Boolean = false, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing?.invoke()
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp),
    )
}

