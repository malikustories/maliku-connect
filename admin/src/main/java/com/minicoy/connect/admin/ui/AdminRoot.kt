package com.minicoy.connect.admin.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.minicoy.connect.admin.data.AdminRepository
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    Dashboard("Dashboard", Icons.Rounded.Dashboard),
    Businesses("Approvals", Icons.Rounded.Storefront),
    Reports("Reports", Icons.Rounded.Flag),
    Users("Users", Icons.Rounded.Group),
    Settings("Settings", Icons.Rounded.Settings),
}

/** Shared bits every screen needs: the repository and a way to show a short message. */
class AdminScope(val repo: AdminRepository, val toast: (String) -> Unit, val goTo: (Int) -> Unit)

@Composable
fun AdminRoot(repo: AdminRepository, onSignedOut: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Badge counts, refreshed by the dashboard.
    var pending by remember { mutableIntStateOf(0) }
    var reports by remember { mutableIntStateOf(0) }
    var refreshKey by remember { mutableStateOf(0) }
    val admin = remember { AdminScope(repo, toast = { m -> scope.launch { snack.showSnackbar(m) } }, goTo = { tab = it }) }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { i, t ->
                    val count = when (t) { Tab.Businesses -> pending; Tab.Reports -> reports; else -> 0 }
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { if (tab == i) refreshKey++ else tab = i },
                        icon = {
                            BadgedBox(badge = { if (count > 0) Badge { Text(if (count > 99) "99+" else "$count") } }) { Icon(t.icon, null) }
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { t ->
                when (Tab.entries[t]) {
                    Tab.Dashboard -> DashboardScreen(admin, refreshKey) { p, r -> pending = p; reports = r }
                    Tab.Businesses -> BusinessesScreen(admin, refreshKey) { pending = it }
                    Tab.Reports -> ReportsScreen(admin, refreshKey) { reports = it }
                    Tab.Users -> UsersScreen(admin)
                    Tab.Settings -> SettingsScreen(admin, onSignOut = {
                        scope.launch { repo.signOut(); onSignedOut() }
                    })
                }
            }
        }
    }
}
