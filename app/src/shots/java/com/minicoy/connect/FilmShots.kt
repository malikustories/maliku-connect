package com.minicoy.connect

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.minicoy.connect.data.OfflineCache
import com.minicoy.connect.data.UsefulNumber
import com.minicoy.connect.data.WeatherHour
import com.minicoy.connect.data.WeatherSnapshot
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.ui.motion.BuoyNavBar
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.NavTab
import com.minicoy.connect.ui.motion.ProvideIdleClock
import com.minicoy.connect.ui.sea.ProvideShore
import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.theme.MinicoyTheme
import com.minicoy.connect.ui.theme.VillagePageBackground
import com.minicoy.connect.ui.theme.VillageThemes
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screens for the launch film's 3D phone: the real pages at full size, with no people or posts in them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FilmShots {
    @get:Rule val rule = createComposeRule()
    private lateinit var app: MinicoyApp

    @Before fun prepare() {
        listOf("http", "https").forEach { System.setProperty("$it.proxyHost", "127.0.0.1"); System.setProperty("$it.proxyPort", "9") }
        com.minicoy.connect.ui.three.setIslandRoofs(VillageThemes.all.values.map { it.primary })
        com.minicoy.connect.ui.three.GlStage.standIn = com.minicoy.connect.ui.three.SoftPainter::paint
        app = startOfflineApp()
        OfflineCache(ApplicationProvider.getApplicationContext()).apply {
            write("weather", WeatherSnapshot("2026-12-22T12:00", 29.0, 33.0, 68, 8.0, 45, 1, true, 30.0, 28.0, "2026-12-22T06:47", "2026-12-22T18:25", 9.0, 0.9, 7.0, 29.0,
                List(6) { WeatherHour("2026-12-22T${12 + it}:00", if (it > 3) 3 else 1, true, 29.0 - it * 0.3) }, System.currentTimeMillis()))
            write("useful_numbers", listOf(UsefulNumber(id = "1", category = "emergency", name = "National emergency", phone = "112", note = "Police, fire and ambulance anywhere in India")))
        }
    }

    private fun run(millis: Int) { var t = 0; while (t < millis) { rule.mainClock.advanceTimeBy(48); Thread.sleep(8); t += 48 } }
    private fun shoot(name: String) {
        val file = File(System.getProperty("shots.dir")!!, "film/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(name: String, dark: Boolean, village: String?, tab: Int?, millis: Int = 1700, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val here = androidx.compose.ui.platform.LocalContext.current
            val wrapped = androidx.compose.runtime.remember { object : android.content.ContextWrapper(here) { override fun getApplicationContext(): android.content.Context = app } }
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalContext provides wrapped) {
                MinicoyTheme(dark, village = VillageThemes.of(village)) { ProvideIdleClock { ProvideShore { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val shore = com.minicoy.connect.ui.sea.LocalShore.current
                    androidx.compose.runtime.LaunchedEffect(Unit) { shore?.tideAt(if (tab != null) 126f else 46f) }
                    Box(Modifier.fillMaxSize().islandPage()) {
                        if (tab != null) VillageThemes.of(village)?.let { VillagePageBackground(it) }
                        // Room where the phone's own clock and signal would be.
                        Box(Modifier.fillMaxSize().padding(top = 22.dp, bottom = if (tab != null) 98.dp else 0.dp)) { content() }
                        if (tab != null) Box(Modifier.align(Alignment.BottomCenter)) {
                            BuoyNavBar(listOf(NavTab("Home", LineIcons.Home), NavTab("Island", LineIcons.News), NavTab("Market", LineIcons.Store), NavTab("Chats", LineIcons.Chat), NavTab("Profile", LineIcons.User)), tab, 0, {})
                        }
                    }
                } } } }
            }
        }
        run(millis); shoot(name)
    }

    @Composable private fun Home() {
        val c = app.container
        val vm: com.minicoy.connect.ui.feed.FeedViewModel = viewModel { com.minicoy.connect.ui.feed.FeedViewModel(c.feedRepository, c.offlineCache) }
        val weather: com.minicoy.connect.ui.weather.WeatherViewModel = viewModel { com.minicoy.connect.ui.weather.WeatherViewModel(c.weatherRepository) }
        com.minicoy.connect.ui.feed.FeedScreen(vm, Profile(id = "me", fullName = "Me", village = "Kudehi"), {}, {}, weather = { com.minicoy.connect.ui.weather.WeatherHero(weather, {}) })
    }
    @Composable private fun Island() {
        val c = app.container
        val vm: com.minicoy.connect.ui.news.NewsViewModel = viewModel { com.minicoy.connect.ui.news.NewsViewModel(c.announcementRepository, c.offlineCache) }
        com.minicoy.connect.ui.news.NewsScreen(vm, false, {}, {}, islandTop = { com.minicoy.connect.ui.island.IslandHub({}, {}, {}, {}) })
    }

    @Test fun homeDay() = show("home-day", false, null, 0) { Home() }
    @Test fun homeNight() = show("home-night", true, null, 0) { Home() }
    @Test fun islandDay() = show("island-day", false, null, 1) { Island() }
    @Test fun islandNight() = show("island-night", true, null, 1) { Island() }
    @Test fun market() = show("market", false, null, 2) {
        val c = app.container
        val vm: com.minicoy.connect.ui.directory.DirectoryViewModel = viewModel { com.minicoy.connect.ui.directory.DirectoryViewModel(c.directoryRepository, com.minicoy.connect.ui.directory.RecentSearches(app), c.offlineCache) }
        com.minicoy.connect.ui.directory.DirectoryScreen(vm, "me", {}, {}, marketTop = { com.minicoy.connect.ui.market.MarketSections({}, {}, {}) })
    }
    @Test fun numbers() = show("numbers", false, null, null) { com.minicoy.connect.ui.island.UsefulNumbersScreen {} }
    @Test fun prayer() = show("prayer", false, null, null) { com.minicoy.connect.ui.island.PrayerScreen {} }
    @Test fun business() = show("business", false, null, null) { com.minicoy.connect.ui.market.EditBusinessScreen(null, {}, {}) }
    @Test fun login() = show("login", false, null, null, 3600) { com.minicoy.connect.ui.auth.AuthFlow() }
    @Test fun splash() = show("splash", false, null, null, 2300) { com.minicoy.connect.ui.splash.SplashIntro(false) {} }
}
