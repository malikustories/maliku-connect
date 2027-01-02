package com.minicoy.connect

import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.minicoy.connect.ui.AppState
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minicoy.connect.data.Appearance
import com.minicoy.connect.ui.splash.SplashIntro
import com.minicoy.connect.ui.motion.ThemeRevealHost
import com.minicoy.connect.ui.motion.ProvideIdleClock
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.activity.viewModels
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.minicoy.connect.data.AuthRepository
import com.minicoy.connect.ui.AppViewModel
import com.minicoy.connect.ui.MinicoyAppRoot
import com.minicoy.connect.ui.profile.CenteredMessage
import com.minicoy.connect.ui.theme.MinicoyTheme
import io.github.jan.supabase.auth.handleDeeplinks

class MainActivity : ComponentActivity() {

    private val container get() = (application as MinicoyApp).container

    private val appVm: AppViewModel by viewModels {
        viewModelFactory {
            initializer { AppViewModel(container.authRepository, container.profileRepository, onSignedOut = { container.offlineCache.clear(); container.postDrafts.clear() }, beforeSignOut = { container.push.unregister() }, cache = container.offlineCache, whenInFront = { container.front.await() }) }
        } as ViewModelProvider.Factory
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The system splash hands straight over to the animated intro (ui/splash), which waits for the session.
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (!container.isBackendConfigured) {
            setContent {
                MinicoyTheme {
                    CenteredMessage("Server not configured", "Add supabase.url and supabase.key to local.properties and rebuild.")
                }
            }
            return
        }

        if (savedInstanceState == null) { handleAuthLink(intent); handlePushTap(intent) }
        val playIntro = savedInstanceState == null
        // The eleven roofs of the 3D island carry the eleven villages' colours.
        container.offlineCache.read<List<com.minicoy.connect.data.model.BusinessCategory>>("categories")?.let { com.minicoy.connect.data.model.Categories.use(it) }
        val settings = container.appConfig  // opened first, so the saved design is in place before anything is drawn
        setContent {
            val design by settings.design.collectAsStateWithLifecycle()
            androidx.compose.runtime.remember(design.villages) { com.minicoy.connect.ui.three.setIslandRoofs(com.minicoy.connect.ui.theme.VillageThemes.all.values.map { it.primary }) }
            val mode by container.appearance.mode.collectAsStateWithLifecycle()
            val dark = when (mode) {
                Appearance.System -> isSystemInDarkTheme()
                Appearance.Light -> false
                Appearance.Dark -> true
            }
            // Status and navigation bar icons follow the app's theme, not just the phone's.
            LaunchedEffect(dark) {
                val style = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            var introDone by rememberSaveable { mutableStateOf(!playIntro) }
            val appState by appVm.state.collectAsStateWithLifecycle()
            // Signed in: register this phone for notifications, asking permission once (Android 13+).
            val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
            ) { container.push.register() }
            val signedIn = appState is AppState.Ready
            LaunchedEffect(signedIn) {
                if (!signedIn) return@LaunchedEffect
                container.push.register()
                val prefs = getSharedPreferences("push", MODE_PRIVATE)
                if (android.os.Build.VERSION.SDK_INT >= 33 && !com.minicoy.connect.data.PushManager.canNotify(this@MainActivity) && !prefs.getBoolean("asked", false)) {
                    prefs.edit().putBoolean("asked", true).apply()
                    askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            // The reveal host sits outside the theme so it can photograph the old one while the new one draws.
            ThemeRevealHost(applyTheme = { toDark -> container.appearance.set(if (toDark) Appearance.Dark else Appearance.Light) }) {
                val accent by container.appearance.accent.collectAsStateWithLifecycle()
                val useVillage by container.appearance.villageColours.collectAsStateWithLifecycle()
                val myVillage = when (val st = appState) {
                    is AppState.Ready -> st.profile.village
                    is AppState.NeedsProfile -> st.profile.village
                    else -> null
                }
                val villageTheme = if (useVillage) com.minicoy.connect.ui.theme.VillageThemes.of(myVillage) else null
                MinicoyTheme(dark, accent, villageTheme, (if (dark) design.night else design.day)?.let { androidx.compose.ui.graphics.Color(it) }) {
                    ProvideIdleClock {
                        // Surface sets the default text/icon colour for every screen (black text in dark mode otherwise).
                        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                          Box(Modifier.fillMaxSize()) {
                            MinicoyAppRoot(appVm)
                            // Remote settings: maintenance, required update, "update available" card.
                            if (introDone) com.minicoy.connect.ui.RemoteGates(isAdmin = (appState as? AppState.Ready)?.profile?.isAdmin == true)
                            if (!introDone) SplashIntro(ready = appState !is AppState.Loading, onFinished = { introDone = true })
                          }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Back in front: pick up role/suspension/privacy changes made elsewhere.
        appVm.refreshProfile()
        // Keep prayer reminders armed (cheap: one alarm), e.g. after the app was updated.
        com.minicoy.connect.data.PrayerReminders.reschedule(this)
        // Remote settings (update notice, banner, feature switches): fetched every time the app comes back.
        lifecycleScope.launch { container.appConfig.refresh() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAuthLink(intent)
        handlePushTap(intent)
    }

    /** A tapped notification carries the screen to open (chat, order, ships, home). */
    private fun handlePushTap(intent: Intent) {
        val route = intent.getStringExtra(com.minicoy.connect.data.MinicoyMessagingService.EXTRA_ROUTE) ?: return
        appVm.openFromNotification(route, intent.getStringExtra(com.minicoy.connect.data.MinicoyMessagingService.EXTRA_ID))
        intent.removeExtra(com.minicoy.connect.data.MinicoyMessagingService.EXTRA_ROUTE)
    }

    /** minicoy://login-callback?code=…  (email confirmed)  or  …/reset?code=…  (password reset) */
    private fun handleAuthLink(intent: Intent) {
        val data = intent.data ?: return
        if (data.scheme != AuthRepository.SCHEME || data.host != AuthRepository.HOST) return
        if (data.path?.startsWith(AuthRepository.RESET_PATH) == true) appVm.onPasswordRecoveryLink()
        container.supabase.handleDeeplinks(intent)
    }
}
