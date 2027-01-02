package com.minicoy.connect

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.minicoy.connect.data.OfflineCache
import com.minicoy.connect.data.WeatherHour
import com.minicoy.connect.data.WeatherSnapshot
import com.minicoy.connect.data.model.FeedPost
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.ui.feed.FeedScreen
import com.minicoy.connect.ui.feed.FeedViewModel
import com.minicoy.connect.ui.motion.BuoyNavBar
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.NavTab
import com.minicoy.connect.ui.motion.ProvideIdleClock
import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.theme.MinicoyTheme
import com.minicoy.connect.ui.theme.VillagePageBackground
import com.minicoy.connect.ui.theme.VillageThemes
import com.minicoy.connect.ui.weather.WeatherHero
import com.minicoy.connect.ui.weather.WeatherViewModel
import java.io.File
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real screens with made-up sample data and no network, drawn to build/shots. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Screens {
    @get:Rule val rule = createComposeRule()
    private lateinit var app: MinicoyApp

    private val me = Profile(id = "me", fullName = "Sample Islander", username = "sample", village = "Kudehi", bio = "Boats, tuna and long evenings at the jetty.", createdAt = "2026-12-01T10:00:00Z", birthdate = "1995-01-01")

    @Before fun prepare() {
        // Nothing here may reach the live server.
        listOf("http", "https").forEach { System.setProperty("$it.proxyHost", "127.0.0.1"); System.setProperty("$it.proxyPort", "9") }
        com.minicoy.connect.ui.three.setIslandRoofs(VillageThemes.all.values.map { it.primary })
        com.minicoy.connect.ui.three.GlStage.standIn = com.minicoy.connect.ui.three.SoftPainter::paint
        app = startOfflineApp()
        val cache = OfflineCache(ApplicationProvider.getApplicationContext())
        cache.write("weather", WeatherSnapshot(
            "2026-12-22T12:00", 29.0, 32.0, 63, 16.0, 45, 1, true, 30.0, 28.0, "2026-12-22T06:46", "2026-12-22T18:25", 9.0, 1.0, 7.0, 29.0,
            List(6) { WeatherHour("2026-12-22T${12 + it}:00", if (it > 3) 3 else 1, true, 29.0 - it * 0.3) }, System.currentTimeMillis(),
        ))
        val long = "The evening race starts from the south jetty at five. All eleven boats are entered this year, and the crews want everyone on the beach early. Bring water and a hat, keep the slip clear for the boats, and please leave your bikes by the school so the road stays open. After the race there is tea for everyone at the club, and the prizes are given before Maghrib."
        cache.write("feed", listOf(
            FeedPost("p1", "a", long, village = "Aloodi", createdAt = "2026-12-22T05:00:00Z", authorName = "Sample Person", authorUsername = "sample_one", likeCount = 24, commentCount = 6, likedByMe = true),
            FeedPost("p2", "b", "Fresh yellowfin at the north jetty this morning.", village = "Sedivalu", createdAt = "2026-12-22T03:00:00Z", authorName = "Another Sample", authorUsername = "sample_two", likeCount = 9, commentCount = 2),
        ))
    }

    private fun shoot(name: String) {
        val file = File(System.getProperty("shots.dir")!!, "$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun run(millis: Int) { var t = 0; while (t < millis) { rule.mainClock.advanceTimeBy(48); Thread.sleep(8); t += 48 } }

    private fun show(dark: Boolean, village: String?, tab: Int?, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val here = androidx.compose.ui.platform.LocalContext.current
            val wrapped = androidx.compose.runtime.remember { object : android.content.ContextWrapper(here) { override fun getApplicationContext(): android.content.Context = app } }
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalContext provides wrapped) { MinicoyTheme(dark, village = VillageThemes.of(village)) { ProvideIdleClock { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize().islandPage()) {
                    if (tab != null) VillageThemes.of(village)?.let { VillagePageBackground(it) }
                    Box(Modifier.fillMaxSize().padding(bottom = if (tab != null) 98.dp else 0.dp)) { content() }
                    if (tab != null) Box(Modifier.align(Alignment.BottomCenter)) {
                        BuoyNavBar(listOf(NavTab("Home", LineIcons.Home), NavTab("Island", LineIcons.News), NavTab("Market", LineIcons.Store), NavTab("Chats", LineIcons.Chat, 3), NavTab("Profile", LineIcons.User)), tab, 0, {})
                    }
                }
            } } } }
        }
    }

    @Composable private fun Feed() {
        val c = app.container
        val vm: FeedViewModel = viewModel { FeedViewModel(c.feedRepository, c.offlineCache) }
        val weather: WeatherViewModel = viewModel { WeatherViewModel(c.weatherRepository) }
        FeedScreen(vm, me, {}, {}, weather = { androidx.compose.foundation.layout.Column { WeatherHero(weather, {}); com.minicoy.connect.ui.island.NextPrayerLine({}, Modifier.padding(top = 12.dp)) } })
    }

    @Test fun home() { show(false, null, 0) { Feed() }; run(1700); shoot("real-home"); rule.onAllNodesWithText("Pull for the next hours", useUnmergedTree = true).onFirst().performClick(); run(900); shoot("real-home-open") }
    @Test fun homeNight() { show(true, "Aloodi", 0) { Feed() }; run(1700); shoot("real-home-night") }
    @Test fun profile() { show(false, "Kudehi", 4) { com.minicoy.connect.ui.social.MyProfileTab(me, {}, {}, {}, {}, { _, _ -> }, {}) }; run(1700); shoot("real-profile") }
    @Test fun settings() { show(false, "Sedivalu", null) { com.minicoy.connect.ui.social.SettingsScreen(me, {}, {}, {}, {}, {}) }; run(1200); shoot("real-settings") }
    // Kendiparty flies a white flag, so every place that shows a village's colours is drawn once for it.
    private val kendi = VillageThemes.of("Kendiparty")!!
    private fun kendiFeed() = OfflineCache(ApplicationProvider.getApplicationContext()).write("feed", listOf(
        FeedPost("p1", "a", "Cricket at the ground this evening. Everyone is welcome.", village = "Kendiparty", createdAt = "2026-12-22T05:00:00Z", authorName = "Sample Person", authorUsername = "sample_one", likeCount = 24, commentCount = 6),
        FeedPost("p2", "b", "Fresh yellowfin at the north jetty this morning.", village = "Aoumagu", createdAt = "2026-12-22T03:00:00Z", authorName = "Another Sample", authorUsername = "sample_two", likeCount = 9, commentCount = 2),
    ))
    @Test fun kendiHome() { kendiFeed(); show(false, "Kendiparty", 0) { Feed() }; run(1700); shoot("kendi-home") }
    /** Settings as the server would send them, saved on the phone before the app opens. */
    private fun designed(json: String) { app.getSharedPreferences("app_config", 0).edit().putString("design", json).commit(); app.container.appConfig }
    @Composable private fun DesignedFeed() {
        val c = app.container; val vm: FeedViewModel = viewModel { FeedViewModel(c.feedRepository, c.offlineCache) }; val weather: WeatherViewModel = viewModel { WeatherViewModel(c.weatherRepository) }
        FeedScreen(vm, me, {}, {}, weather = { com.minicoy.connect.ui.design.HomeSections(com.minicoy.connect.ui.design.appDesign()) { when (it) { "weather" -> WeatherHero(weather, {}); "prayer" -> com.minicoy.connect.ui.island.NextPrayerLine({}) } } })
    }
    @Test fun designEid() { designed("""{"words":{"home_title":"Eid in Maliku"},"greeting":{"text":"Eid Mubarak to every family in Maliku","colour":"#0E6B4F","motif":"moon"},"home":{"order":["greeting","prayer","weather"]}}""")
        show(false, null, 0) { DesignedFeed() }; run(1700); shoot("design-eid") }
    @Test fun designFlag() { designed("""{"villages":{"Aloodi":{"primary":"#6A1B9A","secondary":"#FFFFFF","tertiary":"#38006B"}},"greeting":{"text":"Happy Republic Day","colour":"#F4F6FB","motif":"flag"},"picture":{"url":"https://example.invalid/a.jpg","title":"Boat race on Friday","text":"South jetty, 5 pm"},"home":{"hidden":["weather"]}}""")
        show(true, null, 0) { DesignedFeed() }; run(1700); shoot("design-flag") }
    @Test fun designBroken() { designed("not json at all"); show(false, null, 0) { DesignedFeed() }; run(1700); shoot("design-broken") }
    private fun shop(id: String, name: String, cat: String, kind: String = "shop") = com.minicoy.connect.data.model.Business(id, "o$id", kind, cat, name, "Bada", phone = "0", opensAt = "08:00", closesAt = "21:00")
    private fun someShops() = OfflineCache(ApplicationProvider.getApplicationContext()).write("businesses", listOf(
        shop("1", "Example crafts", "handmade"), shop("2", "Example kitchen", "home_kitchen", "restaurant"), shop("3", "Example juice bar", "juice_snacks", "restaurant"), shop("4", "Example mehndi", "beauty"), shop("5", "Example older shop", "")))
    @Test fun groups() { someShops(); show(false, "Aloodi", null) { androidx.compose.foundation.layout.Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { com.minicoy.connect.ui.market.MarketSections({}, {}, {}) } }; run(1700); shoot("v14-market") }
    @Test fun groupList() { someShops(); show(false, "Aloodi", null) { com.minicoy.connect.ui.market.MarketListScreen("food", {}, {}) }; run(1700); shoot("v14-food") }
    @Test fun newBusiness() { show(false, "Kendiparty", null) { com.minicoy.connect.ui.market.EditBusinessScreen(null, {}, {}) }; run(1200)
        rule.onNode(androidx.compose.ui.test.hasText("Services")).performClick(); run(500); rule.onNode(androidx.compose.ui.test.hasText("Beauty and mehndi")).performClick(); run(500); shoot("v14-form") }
    private val opened = mutableListOf<Any>()
    @Composable private fun Tappable(content: @Composable () -> Unit) = androidx.compose.runtime.CompositionLocalProvider(com.minicoy.connect.ui.components.LocalTapText provides androidx.compose.runtime.remember {
        com.minicoy.connect.ui.components.TapText(listOf(com.minicoy.connect.data.BusinessName("1", "Example crafts", "Bada"), com.minicoy.connect.data.BusinessName("2", "Example kitchen", "Kudehi"))) { opened += it } }, content = content)
    @Test fun mentions() { show(false, "Aloodi", null) { Tappable { androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
        com.minicoy.connect.ui.feed.PostCard(FeedPost("p1", "a", "New bracelets at @Example crafts today. See https://example.com/shop or ask @sample_two.", village = "Aloodi", createdAt = "2026-12-22T05:00:00Z", authorName = "Sample Person"), false, {}, {}, {}, {})
        androidx.compose.material3.Text(com.minicoy.connect.ui.components.tapText("@Example kitchen"), Modifier.testTag("one"))
        var t by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
        com.minicoy.connect.ui.components.MentionTextField(t, { t = it }, "Details", 3, 400)
        androidx.compose.material3.Text("is: $t")
    } } }; run(1200)
        rule.onNode(androidx.compose.ui.test.hasTestTag("one")).performTouchInput { click(centerLeft + androidx.compose.ui.geometry.Offset(60f, 0f)) }; run(300)
        org.junit.Assert.assertEquals(listOf<Any>(com.minicoy.connect.data.TapTarget.Shop("2")), opened.toList())
        val box = rule.onNode(androidx.compose.ui.test.hasSetTextAction()); box.performTextInput("Lunch at @kit"); run(500); shoot("v14-mentions")
        rule.onNode(androidx.compose.ui.test.hasText("Example kitchen · Kudehi")).performClick(); run(500); box.performTextInput("now"); run(500)
        rule.onNode(androidx.compose.ui.test.hasText("is: Lunch at @Example kitchen now")).assertExists() }
    @Test fun ownShips() {
        val now = java.time.OffsetDateTime.now()
        OfflineCache(ApplicationProvider.getApplicationContext()).write("ships", listOf(
            com.minicoy.connect.data.ShipUpdate(-2, now.minusMinutes(5).toString(), "The sailing to Kochi has moved to tomorrow, 9 am. Please be at the jetty by 7:30.", "Schedule January.pdf", true, true, "owner",
                listOf(com.minicoy.connect.data.ShipFile("a.pdf", "Schedule January.pdf", "pdf"), com.minicoy.connect.data.ShipFile("b.jpg", "Photo", "image"))),
            com.minicoy.connect.data.ShipUpdate(106875, now.minusHours(3).toString(), "Sample ship departed from Minicoy to Kochi", null, false, true),
        ))
        show(false, "Kudehi", null) { com.minicoy.connect.ui.island.ShipsScreen {} }; run(1700); shoot("own-ships") }
    @Test fun kendiNight() { kendiFeed(); show(true, "Kendiparty", 0) { Feed() }; run(1700); shoot("kendi-night") }
    @Test fun kendiProfile() { show(false, "Kendiparty", 4) { com.minicoy.connect.ui.social.MyProfileTab(me.copy(village = "Kendiparty"), {}, {}, {}, {}, { _, _ -> }, {}) }; run(1700); shoot("kendi-profile") }
    @Test fun kendiParts() { show(false, "Kendiparty", null) { androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
        com.minicoy.connect.ui.theme.VillageEmblem(kendi, 120.dp)
        com.minicoy.connect.ui.theme.VillageBackdrop(kendi, Modifier.fillMaxWidth().height(96.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)), emblemSize = 84.dp, corner = 24.dp) { androidx.compose.material3.Text("Kendiparty", Modifier.padding(24.dp), color = kendi.onGradient) }
        com.minicoy.connect.ui.components.Button(onClick = {}) { androidx.compose.material3.Text("A button") }
        com.minicoy.connect.ui.social.VillageColoursRow("Kendiparty")
        com.minicoy.connect.ui.feed.PostCard(FeedPost("p1", "a", "Cricket at the ground this evening.", village = "Kendiparty", createdAt = "2026-12-22T05:00:00Z", authorName = "Sample Person", likeCount = 24, commentCount = 6, likedByMe = true), false, {}, {}, {}, {})
    } }; run(1500); shoot("kendi-parts") }
    @Test fun help() { show(true, null, null) { com.minicoy.connect.ui.social.HelpScreen {} }; run(1200); rule.onAllNodesWithContentDescription("Pull to read", useUnmergedTree = true).onFirst().performClick(); run(900); shoot("real-help") }
    @Test fun prayer() { show(false, null, null) { com.minicoy.connect.ui.island.PrayerScreen {} }; run(1200); shoot("real-prayer") }
    @Test fun login() { show(false, null, null) { com.minicoy.connect.ui.auth.AuthFlow() }; run(3600); shoot("real-login"); rule.onAllNodesWithText("I already have an account", useUnmergedTree = true).onFirst().performClick(); run(1800); shoot("real-login-form") }
    // ---- 1.2.0: opened with no signal, from what was saved
    private fun cache() = OfflineCache(ApplicationProvider.getApplicationContext())
    @Test fun homeCloudy() {
        cache().write("weather", cache().read<WeatherSnapshot>("weather")!!.copy(code = 3))
        show(false, null, 0) { Feed() }; run(3400); shoot("off-home-cloudy")
    }
    @Test fun homePartly() {
        cache().write("weather", cache().read<WeatherSnapshot>("weather")!!.copy(code = 2))
        show(false, null, 3) { Feed() }; run(3400); shoot("off-home-partly")
    }
    @Test fun savedShips() {
        cache().write("ships", listOf(com.minicoy.connect.data.ShipUpdate(id = 1, postedAt = "2026-12-26T08:00:00Z", body = "Example sailing notice.", mentionsMinicoy = true)))
        show(false, null, null) { com.minicoy.connect.ui.island.ShipsScreen {} }; run(2400); shoot("off-ships")
    }
    @Test fun savedDonors() {
        cache().write("donors", listOf("B+" to "Bada", "O+" to "Kudehi").mapIndexed { i, (g, v) -> com.minicoy.connect.data.BloodDonor("d$i", g, v, phone = "") })
        show(false, null, null) { com.minicoy.connect.ui.island.DonorsScreen(me, {}, {}) }; run(2400); shoot("off-donors")
    }
    @Test fun savedDraft() {
        com.minicoy.connect.data.PostDrafts(app).write("The evening race starts at five. Everyone is", null)
        show(false, "Bada", null) { com.minicoy.connect.ui.feed.ComposePostScreen(me) {} }; run(1200); shoot("off-draft")
        val box = rule.onNode(androidx.compose.ui.test.hasSetTextAction())
        box.performTextInput(" wel"); run(100); box.performTextInput("come."); run(500)
        val typed = box.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
        org.junit.Assert.assertEquals("The evening race starts at five. Everyone is welcome.", typed)
        com.minicoy.connect.data.PostDrafts(app).clear()
    }
    @Test fun homeLargeText() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        show(true, "Kudehi", 0) { Feed() }; run(1700); shoot("off-home-large")
    }
    @Test fun compose() { show(false, "Bada", null) { com.minicoy.connect.ui.feed.ComposePostScreen(me) {} }; run(1200); shoot("real-compose") }
    @Test fun market() { show(false, "Kendiparty", 2) {
        val c = app.container
        val vm: com.minicoy.connect.ui.directory.DirectoryViewModel = viewModel { com.minicoy.connect.ui.directory.DirectoryViewModel(c.directoryRepository, com.minicoy.connect.ui.directory.RecentSearches(app), c.offlineCache) }
        com.minicoy.connect.ui.directory.DirectoryScreen(vm, "me", {}, {}, marketTop = { com.minicoy.connect.ui.market.MarketSections({}, {}, {}) })
    }; run(1700); shoot("real-market") }
    @Test fun island() { show(true, "Kudehi", 1) {
        val c = app.container
        val vm: com.minicoy.connect.ui.news.NewsViewModel = viewModel { com.minicoy.connect.ui.news.NewsViewModel(c.announcementRepository, c.offlineCache) }
        com.minicoy.connect.ui.news.NewsScreen(vm, false, {}, {}, islandTop = { com.minicoy.connect.ui.island.IslandHub({}, {}, {}, {}) })
    }; run(1700); shoot("real-island") }
    @Test fun numbers() { show(false, "Funhilol", null) { com.minicoy.connect.ui.island.UsefulNumbersScreen {} }; run(1400); shoot("real-numbers") }
}

/** The real app object, started by hand after the setup a phone does through content providers. */
internal fun startOfflineApp(): MinicoyApp {
    val base = ApplicationProvider.getApplicationContext<android.app.Application>()
    val init = Class.forName("com.russhwolf.settings.SettingsInitializer").getDeclaredConstructor().apply { isAccessible = true }.newInstance()
    init.javaClass.methods.first { it.name == "create" && it.parameterTypes.contentEquals(arrayOf(android.content.Context::class.java)) }.apply { isAccessible = true }.invoke(init, base)
    return MinicoyApp().also { a ->
        android.content.ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", android.content.Context::class.java).apply { isAccessible = true }.invoke(a, base)
        val made = com.minicoy.connect.data.AppContainer(a)
        MinicoyApp::class.java.getDeclaredField("container").apply { isAccessible = true }.set(a, made)
    }
}
