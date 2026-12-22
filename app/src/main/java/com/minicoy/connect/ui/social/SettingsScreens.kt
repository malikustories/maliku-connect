package com.minicoy.connect.ui.social

import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import com.minicoy.connect.ui.components.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.minicoy.connect.ui.components.Switch
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minicoy.connect.BuildConfig
import com.minicoy.connect.data.Appearance
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.MinicoyTextField
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.motion.LocalThemeSwitcher
import com.minicoy.connect.ui.motion.ThemeToggle
import com.minicoy.connect.ui.theme.LocalDarkTheme
import kotlinx.coroutines.launch

/** Settings hub: everything private lives here, never on the public profile. */
@Composable
fun SettingsScreen(
    profile: Profile,
    onBack: () -> Unit,
    onPrivacy: () -> Unit,
    onAccount: () -> Unit,
    onBlocked: () -> Unit,
    onHelp: () -> Unit,
) {
    var choosingAppearance by remember { mutableStateOf(false) }
    val appearanceStore = appContainer().appearance
    val appearance by appearanceStore.mode.collectAsStateWithLifecycle()
    val switcher = LocalThemeSwitcher.current
    val isDark = LocalDarkTheme.current
    val rowCenter = remember { floatArrayOf(0f, 0f) }
    val choose: (Appearance) -> Unit = { option ->
        choosingAppearance = false
        val toDark = option == Appearance.Dark
        if (option != Appearance.System && toDark != isDark && switcher != null) switcher.switchTo(toDark, Offset(rowCenter[0], rowCenter[1]))
        else appearanceStore.set(option)
    }

    SubScreen("Settings and privacy", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 32.dp)) {
            SectionLabel("Your account")
            Group {
                MenuRow(Icons.Rounded.Key, "Account", "Email, password, devices, delete account") { onAccount() }
                MenuRow(
                    Icons.Rounded.Lock, "Privacy",
                    buildString {
                        append(if (profile.isPrivate) "Private account" else "Public account")
                        append(" · ")
                        append(if (profile.allowMessages == "everyone") "Anyone can message" else "Messages from people you follow")
                    },
                ) { onPrivacy() }
                MenuRow(Icons.Rounded.Block, "Blocked people", "People you've hidden") { onBlocked() }
            }
            SectionLabel("Notifications")
            Group { NotificationSwitches() }
            SectionLabel("Display")
            Group {
                Column(Modifier.onGloballyPositioned { c ->
                    val pos = c.positionInRoot()
                    rowCenter[0] = pos.x + c.size.width / 2f
                    rowCenter[1] = pos.y + c.size.height / 2f
                }) {
                    MenuRow(
                        Icons.Rounded.DarkMode, "Appearance",
                        if (appearance == Appearance.System) "Same as phone" else appearance.label,
                        trailing = { ThemeToggle() },
                    ) { choosingAppearance = true }
                }
                VillageColoursRow(profile.village)
                AccentPicker()
            }
            SectionLabel("Support")
            Group {
                MenuRow(Icons.AutoMirrored.Rounded.HelpOutline, "Help and guidelines", "How Minicoy Connect works") { onHelp() }
                // Staff only: checks crash reporting end to end without crashing the app.
                if (profile.isStaff) {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    MenuRow(Icons.Rounded.BugReport, "Send a test crash report", "Staff only: checks that crash reports reach Firebase") {
                        com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().apply {
                            recordException(RuntimeException("Test crash report from Settings (version ${BuildConfig.VERSION_NAME})"))
                            sendUnsentReports()
                        }
                        android.widget.Toast.makeText(ctx, "Test report sent. It shows in Firebase Crashlytics within a few minutes.", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }
            Text(
                "Minicoy Connect ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
            )
        }
    }

    if (choosingAppearance) AlertDialog(
        onDismissRequest = { choosingAppearance = false },
        title = { Text("Appearance") },
        text = {
            Column {
                Appearance.entries.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                            .selectable(selected = appearance == option, role = Role.RadioButton) { choose(option) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = appearance == option, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(option.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosingAppearance = false }) { Text("Done") } },
    )
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface)) { content() }
}

// ---------------------------------------------------------------------------------- privacy

@Composable
fun PrivacyScreen(profile: Profile, onBack: () -> Unit, onSaved: (Profile) -> Unit) {
    val repo = appContainer().profileRepository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var current by remember(profile) { mutableStateOf(profile) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); message = null } }

    fun save(isPrivate: Boolean = current.isPrivate, lastSeen: Boolean = current.showLastSeen, allow: String = current.allowMessages, birthday: Boolean = current.showBirthday) {
        if (busy) return
        val before = current
        current = current.copy(isPrivate = isPrivate, showLastSeen = lastSeen, allowMessages = allow, showBirthday = birthday) // instant feedback
        busy = true
        scope.launch {
            try {
                val saved = repo.updatePrivacy(profile.id, isPrivate, lastSeen, allow, birthday)
                current = saved
                onSaved(saved)
            } catch (e: Exception) {
                current = before
                message = e.toUserMessage()
            } finally { busy = false }
        }
    }

    SubScreen("Privacy", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 32.dp)) {
            SectionLabel("Birthday")
            Group {
                SwitchRow(
                    Icons.Rounded.Cake, "Celebrate my birthday publicly",
                    if (current.showBirthday) "On your birthday everyone sees a birthday banner and can send a wish. Your age and year are never shown."
                    else "Private: nobody sees your birthday. Change your date of birth in Edit profile.",
                    current.showBirthday, enabled = !busy && current.birthdate != null,
                ) { save(birthday = it) }
            }
            SectionLabel("Who sees your posts")
            Group {
                SwitchRow(
                    Icons.Rounded.Lock, "Private account",
                    if (current.isPrivate) "Only followers you approve see your posts and lists. Your name, photo and bio stay visible so people can find you."
                    else "Anyone on Minicoy Connect can see your posts. Turn on to approve each follower.",
                    current.isPrivate, enabled = !busy,
                ) { save(isPrivate = it) }
            }
            if (current.isPrivate && !profile.isPrivate) Text(
                "People who already follow you keep following.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            SectionLabel("Activity status")
            Group {
                SwitchRow(
                    Icons.Rounded.Visibility, "Show when I'm online",
                    "Others see \"Online\" and your last seen time in chats. When off, your last seen is cleared.",
                    current.showLastSeen, enabled = !busy,
                ) { save(lastSeen = it) }
            }
            SectionLabel("Who can message you")
            Group {
                listOf("everyone" to "Everyone", "following" to "Only people I follow").forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .selectable(selected = current.allowMessages == value, enabled = !busy, role = Role.RadioButton) { save(allow = value) }
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current.allowMessages == value, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Text(
                "Existing chats stay open. Island staff can always message you about moderation.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            SectionLabel("Always private")
            Text(
                "Your email address, your role and your settings are never shown to other people.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }
}

@Composable
private fun SwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    MenuRow(icon, title, body, trailing = {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }) { if (enabled) onChange(!checked) }
}

// ---------------------------------------------------------------------------------- account

@Composable
fun AccountScreen(
    profile: Profile,
    onBack: () -> Unit,
    onSignOut: (everywhere: Boolean) -> Unit,
) {
    val container = appContainer()
    val auth = container.authRepository
    val email = remember { auth.currentEmail() }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var message by remember { mutableStateOf<String?>(null) }
    var changingPassword by remember { mutableStateOf(false) }
    var confirmEverywhere by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); message = null } }

    SubScreen("Account", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 32.dp)) {
            SectionLabel("Sign-in")
            Group {
                MenuRow(Icons.Rounded.Email, "Email", "${email ?: "Unknown"}\nOnly you can see this.") { }
                MenuRow(Icons.Rounded.Key, "Change password", "You'll need your current password") { changingPassword = true }
            }
            SectionLabel("Devices")
            Group {
                MenuRow(Icons.AutoMirrored.Rounded.Logout, "Log out", "On this phone") { onSignOut(false) }
                MenuRow(Icons.Rounded.Devices, "Log out of all devices", "Ends every session, on all phones") { confirmEverywhere = true }
            }
            SectionLabel("Danger zone")
            Group {
                MenuRow(Icons.Rounded.DeleteForever, "Delete account", "Removes your profile, posts, comments, likes and messages", danger = true) { deleting = true }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }

    if (changingPassword) ChangePasswordDialog(
        onDismiss = { changingPassword = false },
        onChange = { current, new, done ->
            scope.launch {
                try {
                    auth.changePassword(current, new)
                    changingPassword = false
                    message = "Password changed."
                    done(null)
                } catch (e: Exception) { done(e.toUserMessage()) }
            }
        },
    )

    if (confirmEverywhere) AlertDialog(
        onDismissRequest = { confirmEverywhere = false },
        title = { Text("Log out everywhere?") },
        text = { Text("You'll be logged out on this phone and every other device. Use this if you lost a phone or think someone else knows your password.") },
        confirmButton = { TextButton(onClick = { confirmEverywhere = false; onSignOut(true) }) { Text("Log out everywhere") } },
        dismissButton = { TextButton(onClick = { confirmEverywhere = false }) { Text("Cancel") } },
    )

    if (deleting) DeleteAccountDialog(
        username = profile.username,
        onDismiss = { deleting = false },
        onDelete = { typed, done ->
            scope.launch {
                try {
                    container.profileRepository.deleteAccount(typed)
                    deleting = false
                    onSignOut(false)
                    done(null)
                } catch (e: Exception) { done(e.toUserMessage()) }
            }
        },
    )
}

@Composable
private fun ChangePasswordDialog(onDismiss: () -> Unit, onChange: (String, String, (String?) -> Unit) -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Change password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MinicoyTextField(current, { current = it; error = null }, "Current password", isPassword = true, keyboardType = KeyboardType.Password)
                MinicoyTextField(new, { new = it; error = null }, "New password", isPassword = true, keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done, supportingText = "At least 8 characters")
                ErrorBanner(error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && current.isNotEmpty() && new.length >= 8,
                onClick = {
                    busy = true
                    onChange(current, new) { err -> busy = false; error = err }
                },
            ) { Text(if (busy) "Saving…" else "Change") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}

@Composable
private fun DeleteAccountDialog(username: String?, onDismiss: () -> Unit, onDelete: (String, (String?) -> Unit) -> Unit) {
    var typed by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val expected = username ?: "delete"
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "This permanently deletes your profile, posts, comments, likes, follows, saved posts, listings and messages, and their photos. It can't be undone. Groups you made stay for the other members.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("Type ${if (username != null) "@$username" else "delete"} to confirm.", style = MaterialTheme.typography.labelLarge)
                MinicoyTextField(typed, { typed = it; error = null }, if (username != null) "Your username" else "Type delete", imeAction = ImeAction.Done)
                ErrorBanner(error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && typed.trim().trimStart('@').lowercase() == expected,
                onClick = { busy = true; onDelete(typed) { err -> busy = false; error = err } },
            ) { Text(if (busy) "Deleting…" else "Delete forever", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------------------------- help

@Composable
fun HelpScreen(onBack: () -> Unit) {
    SubScreen("Help and guidelines", onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HelpBlock("Be a good neighbour", "Minicoy Connect is for the people of Maliku. Be kind, share what's useful, and treat others the way you'd want your family treated.")
            HelpBlock("Not allowed", "Abuse, threats, hate, spam and advertising scams, sharing someone's private information or photos without permission, and false news that could hurt people.")
            HelpBlock("Reporting", "Use Report on any post, comment, listing, message or profile. Island moderators review every report. The person you report isn't told who reported them.")
            HelpBlock("Blocking", "Blocking hides someone everywhere: posts, comments, news, listings and chats. You also stop following each other. They aren't told. Unblock any time from Settings → Blocked people.")
            HelpBlock("Private accounts", "With a private account only followers you approve see your posts and who you follow. Your name, @username, photo and bio stay visible so people can find you.")
            HelpBlock("Usernames", "Your @username is unique. You can change it once every 30 days. An old username is held for 14 days so nobody can pretend to be you.")
            HelpBlock("Your email", "Your email is only used to sign in and reset your password. It is never shown to other people or to moderators in the app.")
            HelpBlock("Official news", "Notices marked Official come from island staff. Community notices come from members and haven't been checked.")
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HelpBlock(title: String, body: String) {
    val drawer = com.minicoy.connect.ui.components.rememberDragOutState()
    Column(Modifier.fillMaxWidth().islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).padding(start = 18.dp, end = 18.dp, top = 16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        com.minicoy.connect.ui.components.DragOut(drawer, openLabel = "Pull to read", quiet = true) {
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    }
}



/** Row of island colours; tapping one recolours the whole app straight away. */
@Composable
fun AccentPicker() {
    val store = appContainer().appearance
    val current by store.accent.collectAsStateWithLifecycle()
    val dark = LocalDarkTheme.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Palette, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(16.dp))
            Column {
                Text("App colour", style = MaterialTheme.typography.bodyLarge)
                Text(current.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            com.minicoy.connect.data.AccentColor.entries.forEach { a ->
                val c = androidx.compose.ui.graphics.Color(if (dark) a.dark else a.light)
                val on = a == current
                val ring by androidx.compose.animation.core.animateDpAsState(if (on) 3.dp else 0.dp, label = "ring")
                val scale by androidx.compose.animation.core.animateFloatAsState(
                    if (on) 1f else 0.86f, androidx.compose.animation.core.spring(dampingRatio = 0.5f), label = "dot",
                )
                Box(
                    Modifier.size(48.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .selectable(selected = on, role = Role.RadioButton) { store.setAccent(a) }
                        .semantics { contentDescription = "${a.label} colour" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(40.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                            .border(ring, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f), androidx.compose.foundation.shape.CircleShape)
                            .padding(ring + 2.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(c),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.animation.AnimatedVisibility(on, enter = androidx.compose.animation.scaleIn(), exit = androidx.compose.animation.scaleOut()) {
                            Icon(Icons.Rounded.Check, null, tint = if (dark) MaterialTheme.colorScheme.background else androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}


/** Use my village's colours and emblem for the whole app (on by default when I have a village). */
@Composable
fun VillageColoursRow(village: String?) {
    val store = appContainer().appearance
    val on by store.villageColours.collectAsStateWithLifecycle()
    val vt = com.minicoy.connect.ui.theme.VillageThemes.of(village) ?: return
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(vt.gradient)), contentAlignment = Alignment.Center) {
            com.minicoy.connect.ui.theme.VillageEmblem(vt, 26.dp)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("${vt.village} colours", style = MaterialTheme.typography.bodyLarge)
            Text(if (on) "Your village's colours and emblem across the app" else "Off: the app colour below is used", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        com.minicoy.connect.ui.components.Switch(on, store::setVillageColours)
    }
}


/** Which notifications this phone gets. Saved on the server for this phone only. */
@Composable
fun NotificationSwitches() {
    val push = appContainer().push
    val p by push.prefs.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val allowed = com.minicoy.connect.data.PushManager.canNotify(context)
    Column {
        if (!allowed) Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Notifications are off for Minicoy Connect on this phone.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                runCatching {
                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }) { Text("Turn on") }
        }
        SwitchRow(Icons.Rounded.ChatBubbleOutline, "Messages", "New chat messages (muted chats stay quiet)", p.messages, true) { push.update(p.copy(messages = it)) }
        SwitchRow(Icons.Rounded.ShoppingBag, "Orders", "New orders for your restaurant, and your order's status", p.orders, true) { push.update(p.copy(orders = it)) }
        SwitchRow(Icons.Rounded.DirectionsBoat, "Ship updates", "LakShip posts about Minicoy (unofficial)", p.ships, true) { push.update(p.copy(ships = it)) }
        SwitchRow(Icons.Rounded.Cake, "Birthday wishes", "When someone wishes you a happy birthday", p.birthdays, true) { push.update(p.copy(birthdays = it)) }
    }
}
