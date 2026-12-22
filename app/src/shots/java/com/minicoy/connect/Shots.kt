package com.minicoy.connect

import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.foundation.layout.size
import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.components.Button
import com.minicoy.connect.ui.components.DragOut
import com.minicoy.connect.ui.components.FilledTonalIconButton
import com.minicoy.connect.ui.components.IconButton
import com.minicoy.connect.ui.components.IslandChip
import com.minicoy.connect.ui.components.OutlinedButton
import com.minicoy.connect.ui.components.PrimaryButton
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.components.Switch
import com.minicoy.connect.ui.components.TextButton
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.components.rememberDragOutState
import com.minicoy.connect.ui.island.IslandTilesPreview
import com.minicoy.connect.ui.motion.BuoyNavBar
import com.minicoy.connect.ui.motion.KineticText
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.NavTab
import com.minicoy.connect.ui.motion.ProvideIdleClock
import com.minicoy.connect.ui.motion.TapFx
import com.minicoy.connect.ui.motion.WaveHeader
import com.minicoy.connect.ui.sea.Beach
import com.minicoy.connect.ui.sea.BeachHero
import com.minicoy.connect.ui.sea.ProvideShore
import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.splash.SplashIntro
import com.minicoy.connect.ui.theme.MinicoyTheme
import com.minicoy.connect.ui.theme.VillagePageBackground
import com.minicoy.connect.ui.theme.VillageThemes
import com.minicoy.connect.ui.three.Thing
import com.minicoy.connect.ui.weather.Sky
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws the main looks of the app to build/shots, so a design change can be seen without a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h860dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Shots {
    @get:Rule val rule = createComposeRule()

    @org.junit.Before fun paint3d() {
        com.minicoy.connect.ui.three.setIslandRoofs(VillageThemes.all.values.map { it.primary })
        com.minicoy.connect.ui.three.GlStage.standIn = com.minicoy.connect.ui.three.SoftPainter::paint
    }

    private fun shoot(name: String) {
        val file = File(System.getProperty("shots.dir")!!, "$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Runs the animations on, giving the background painters real time to deliver. */
    private fun run(millis: Int) { var t = 0; while (t < millis) { rule.mainClock.advanceTimeBy(48); Thread.sleep(6); t += 48 } }

    private fun show(dark: Boolean, village: String? = null, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MinicoyTheme(dark, village = VillageThemes.of(village)) { ProvideIdleClock { ProvideShore { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } } } }
        }
    }

    @Composable
    private fun Login(isDay: Boolean) = Column(Modifier.fillMaxSize().islandPage()) {
        BeachHero(remember { Beach() }, Sky.Partly, isDay, Modifier.fillMaxWidth().weight(1f))
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 40.dp)) {
            KineticText("Maliku, together", MaterialTheme.typography.displaySmall, MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(6.dp))
            Text("News, events, services and neighbours from every village of Minicoy, in one place.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(22.dp))
            PrimaryButton("Create account with email", {})
            Spacer(Modifier.height(12.dp))
            SecondaryButton("I already have an account", {})
        }
    }

    @Composable
    private fun Home(title: String, thing: Thing?) = Box(Modifier.fillMaxSize().islandPage()) {
        com.minicoy.connect.ui.theme.LocalVillageTheme.current?.let { VillagePageBackground(it) }
        var tab by remember { mutableIntStateOf(1) }
        Column(Modifier.padding(top = 24.dp)) {
            WaveHeader(title, subtitle = "News, events, ship times and notices", thing = thing)
            Spacer(Modifier.height(16.dp))
            IslandTilesPreview()
        }
        Box(Modifier.align(Alignment.BottomCenter)) {
            BuoyNavBar(listOf(NavTab("Home", LineIcons.Home), NavTab("Island", LineIcons.News), NavTab("Market", LineIcons.Store), NavTab("Chats", LineIcons.Chat, 3), NavTab("Profile", LineIcons.User)), tab, 0, { tab = it })
        }
    }

    @Composable
    private fun Gallery() = Column(Modifier.fillMaxSize().islandPage().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        KineticText("Maliku today", MaterialTheme.typography.headlineLarge, MaterialTheme.colorScheme.onBackground)
        PrimaryButton("Create a post", {})
        SecondaryButton("Try again", {})
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button({}, fx = TapFx.Splash) { Text("Splash") }
            OutlinedButton({}, fx = TapFx.Hearts) { Text("Follow") }
            TextButton({}, fx = TapFx.Sunrise) { Text("All news") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({}) { Icon(Icons.Rounded.Favorite, null) }
            FilledTonalIconButton({}) { Icon(Icons.Rounded.Share, null) }
            Button({}, fx = TapFx.Ring) { Icon(Icons.Rounded.Call, null); Text("Call") }
            Switch(true, {}); Switch(false, {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { IslandChip("All", true, {}); IslandChip("News", false, {}, icon = Icons.Rounded.Add); IslandChip("Events", false, {}) }
        val drawer = rememberDragOutState()
        Surface(Modifier.fillMaxWidth().islandCard()) {
            Column(Modifier.padding(horizontal = 18.dp).padding(top = 16.dp)) {
                Text("Be a good neighbour", style = MaterialTheme.typography.titleMedium)
                DragOut(drawer, openLabel = "Pull to read") { Text("Minicoy Connect is for the people of Maliku. Be kind, share what's useful, and treat others the way you'd want your family treated.", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }

    @Test fun loginDay() { show(false) { Login(true) }; run(2600); shoot("login-day") }
    @Test fun loginNight() { show(true) { Login(false) }; run(2600); shoot("login-night") }
    @Test fun homeDay() { show(false) { Home("Island", null) }; run(1800); shoot("island-day") }
    @Test fun homeNight() { show(true) { Home("Market", Thing.Shop) }; run(1800); shoot("market-night") }
    @Test fun homeVillage() { show(false, "Kudehi") { Home("Chats", Thing.Chat) }; run(1800); shoot("chats-kudehi") }
    @Test fun buttons() {
        show(false) { Gallery() }; run(1500); shoot("gallery-1")
        listOf("Create a post", "Splash", "Follow", "Call", "Pull to read").forEach { rule.onNodeWithText(it, useUnmergedTree = true).performClick() }
        rule.mainClock.advanceTimeBy(190); shoot("gallery-2"); run(1200); shoot("gallery-3")
    }
    @Test fun empties() {
        show(false) { Column(Modifier.fillMaxSize().islandPage().padding(top = 30.dp)) {
            com.minicoy.connect.ui.components.EmptyState("No polls yet", "Ask the island something: best time for a meeting, which game to play on Eid.", ctaLabel = "Create a poll", thing = Thing.Ballot)
            com.minicoy.connect.ui.components.EmptyState("Nothing here yet", "Fishermen: post what you caught today with the price per kg.", ctaLabel = "Post", thing = Thing.Fish)
        } }
        run(1500); shoot("empties")
    }
    @Test fun buttonsNight() { show(true) { Gallery() }; run(1500); shoot("gallery-night") }
    @Test fun splash() {
        var ready by mutableStateOf(false)
        show(false) { SplashIntro(ready) {} }
        run(150); shoot("splash-1"); run(450); shoot("splash-2"); run(700); shoot("splash-3"); run(800); shoot("splash-4")
        ready = true; run(330); shoot("splash-5"); run(500); shoot("splash-6")
    }
    @Test fun toggle() {
        show(false) { Column(Modifier.fillMaxSize().islandPage().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            com.minicoy.connect.ui.motion.ThemeToggle(); com.minicoy.connect.ui.motion.ThemeToggle(compact = true)
            listOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1f).forEach { q -> androidx.compose.foundation.Canvas(Modifier.size(152.dp, 84.dp)) { with(com.minicoy.connect.ui.motion.LagoonPreview) { paint(q, 1.3f) } } }
        } }
        run(400); shoot("toggle")
    }
    private fun sample(): android.net.Uri {
        // A made-up picture: beach, sun and a grid, taller than wide.
        val b = Bitmap.createBitmap(900, 1400, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val p = android.graphics.Paint(1)
        c.drawColor(0xFF7CC9EE.toInt()); p.color = 0xFFFFD257.toInt(); c.drawCircle(640f, 300f, 130f, p); p.color = 0xFF1FA9B8.toInt(); c.drawRect(0f, 760f, 900f, 1100f, p); p.color = 0xFFF1DCB4.toInt(); c.drawRect(0f, 1100f, 900f, 1400f, p)
        p.color = 0xFFEE6A4D.toInt(); c.drawCircle(400f, 700f, 170f, p); p.color = 0xFF17394E.toInt(); c.drawRect(260f, 860f, 540f, 1200f, p)
        val f = File(androidx.test.core.app.ApplicationProvider.getApplicationContext<Application>().cacheDir, "sample.jpg"); f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        return android.net.Uri.fromFile(f)
    }
    @Test fun cropper() {
        val uri = sample(); var cut: android.net.Uri? = null
        show(false) { com.minicoy.connect.ui.components.PhotoCropper(uri, com.minicoy.connect.ui.components.CropFor.Avatar, { cut = it }, {}) }
        run(900); shoot("crop-1")
        val photo = rule.onNodeWithContentDescription("Photo. Drag to move, pinch to zoom.")
        photo.performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, 90f)); moveBy(androidx.compose.ui.geometry.Offset(0f, 200f)) }
        run(150); shoot("crop-2"); photo.performTouchInput { up() }; run(1200)
        rule.onNodeWithContentDescription("Turn a quarter").performClick(); run(200); shoot("crop-3"); run(1300)
        rule.onNodeWithText("Use this photo").performClick(); run(900)
        val out = android.graphics.BitmapFactory.decodeFile(cut!!.path!!)
        File(System.getProperty("shots.dir")!!, "crop-result.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        org.junit.Assert.assertEquals(out.width, out.height)
    }
    @Test fun cropperCover() {
        val uri = sample(); var cut: android.net.Uri? = null
        show(true) { com.minicoy.connect.ui.components.PhotoCropper(uri, com.minicoy.connect.ui.components.CropFor.Cover, { cut = it }, {}) }
        run(900); shoot("crop-cover"); rule.onNodeWithText("Use this photo").performClick(); run(900)
        val out = android.graphics.BitmapFactory.decodeFile(cut!!.path!!)
        org.junit.Assert.assertEquals(3f, out.width / out.height.toFloat(), 0.02f)
    }
    @Test fun splashNight() { show(true) { SplashIntro(false) {} }; run(2200); shoot("splash-night") }
}
