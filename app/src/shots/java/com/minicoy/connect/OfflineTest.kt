package com.minicoy.connect

import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.minicoy.connect.data.AppFront
import com.minicoy.connect.data.AuthRepository
import com.minicoy.connect.data.FeedRepository
import com.minicoy.connect.data.OfflineCache
import com.minicoy.connect.data.PostDrafts
import com.minicoy.connect.data.ProfileRepository
import com.minicoy.connect.data.SavedUser
import com.minicoy.connect.data.SessionNotReadyException
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.ui.AppState
import com.minicoy.connect.ui.AppViewModel
import com.minicoy.connect.ui.feed.ComposePostViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineCapability
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.callContext
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.websocket.WebSocketCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import java.io.File
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Opening and using the app with no signal, and drafts. The "server" is made up; nothing connects anywhere. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OfflineTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val me = Profile(id = "me", fullName = "Sample Islander", username = "sample", village = "Kudehi", birthdate = "1995-01-01")
    private val cache by lazy { OfflineCache(context) }
    private val drafts by lazy { PostDrafts(context) }
    private lateinit var client: SupabaseClient
    @Volatile private var signal = false
    private val asked = java.util.concurrent.CopyOnWriteArrayList<String>()

    private inner class Engine : HttpClientEngineBase("made-up") {
        override val config = HttpClientEngineConfig()
        override val supportedCapabilities: Set<HttpClientEngineCapability<*>> = setOf(HttpTimeoutCapability, WebSocketCapability)
        @InternalAPI override suspend fun execute(data: HttpRequestData): HttpResponseData {
            val path = data.url.encodedPath.substringAfterLast('/')
            asked += path
            if (!signal) throw IOException("no signal")
            val body = when (path) {
                "token" -> """{"access_token":"new","refresh_token":"new","expires_in":3600,"token_type":"bearer","user":{"id":"me","aud":"authenticated"}}"""
                "my_profile" -> Json { encodeDefaults = true }.encodeToString(listOf(me.copy(fullName = "Fresh Name")))
                else -> "[]"
            }
            return HttpResponseData(HttpStatusCode.OK, GMTDate(), headersOf("Content-Type", "application/json"), HttpProtocolVersion.HTTP_1_1, ByteReadChannel(body), callContext())
        }
    }

    @Before fun prepare() {
        startOfflineApp()
        cache.clear(); drafts.clear(); SavedUser.id = null
        // Signed in yesterday: the login has run out and has to be renewed, which needs signal.
        val old = UserSession("old", "old", expiresIn = 3600, tokenType = "bearer", user = UserInfo(aud = "authenticated", id = "me"), expiresAt = Clock.System.now() - 20.hours)
        client = createSupabaseClient("https://example.invalid", "example") {
            httpEngine = Engine()
            install(Auth) { sessionManager = MemorySessionManager(old); retryDelay = 300.milliseconds; enableLifecycleCallbacks = false }
            install(Postgrest); install(Storage); install(Realtime)
        }
    }

    @After fun stop() = runBlocking { client.close() }

    private fun until(what: String, seconds: Int = 10, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!done()) { assertTrue("waiting for: $what", System.currentTimeMillis() < end); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
    }

    private fun open() = AppViewModel(AuthRepository(client), ProfileRepository(client), onSignedOut = { cache.clear() }, cache = cache)

    @Test fun `opens from the saved copy with no signal, then goes live by itself`() {
        cache.write("me", me)
        val vm = open()
        until("the saved profile") { vm.state.value is AppState.Ready }
        assertEquals(AppState.Ready(me, saved = true), vm.state.value)
        // My id is known, but nothing may be asked as a stranger: empty answers would wipe the saved lists.
        val feed = FeedRepository(client, AppFront())
        assertEquals("me", feed.myId)
        signal = true   // back, but the login isn't renewed in this very instant
        asked.clear()
        if (client.let { AuthRepository(it).currentUserId() } == null) {
            val failure = runCatching { runBlocking { feed.loadPage(null, null) } }.exceptionOrNull()
            if (AuthRepository(client).currentUserId() == null) assertTrue("got $failure", failure is SessionNotReadyException)
        }
        until("the live profile") { (vm.state.value as? AppState.Ready)?.saved == false }
        assertEquals("Fresh Name", (vm.state.value as AppState.Ready).profile.fullName)
        assertEquals("saved for next time", "Fresh Name", cache.read<Profile>("me")?.fullName)
    }

    @Test fun `nothing saved and no signal says so, and trying again does not sign out`() {
        val vm = open()
        until("the message") { vm.state.value is AppState.LoadFailed }
        vm.retry()
        repeat(10) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
        assertTrue("${vm.state.value}", vm.state.value is AppState.LoadFailed)
        signal = true
        until("the app") { vm.state.value is AppState.Ready }
        assertFalse((vm.state.value as AppState.Ready).saved)
    }

    @Test fun `somebody else's saved profile gives way to mine`() {
        cache.write("me", me.copy(id = "other"))
        signal = true
        val vm = open()
        until("my own profile") { (vm.state.value as? AppState.Ready)?.saved == false }
        assertEquals("me", (vm.state.value as AppState.Ready).profile.id)
        assertEquals("me", cache.read<Profile>("me")?.id)
    }

    private fun picture(name: String): Uri {
        val f = File(context.cacheDir, name)
        f.outputStream().use { Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF2288AA.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(f)
    }

    private fun page() = ComposePostViewModel(FeedRepository(client, AppFront()), "Kudehi", drafts)
    private fun pass(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(millis))
    private fun photos() = File(context.noBackupFilesDir, "post-draft").listFiles().orEmpty().filter { it.extension == "jpg" }

    @Test fun `a half-written post with its photo is there next time`() {
        val first = page()
        assertFalse(first.state.value.restored)
        first.onBody("Boat race on Fri")
        val picked = picture("picked.jpg")
        first.onPhoto(picked)
        pass(500)
        until("the photo copied in") { pass(50); first.state.value.photo != picked && drafts.read()?.photo != null }
        File(picked.path!!).delete()   // as when Android takes the picked photo back
        val again = page().state.value
        assertEquals("Boat race on Fri", again.body)
        assertTrue(again.restored)
        assertTrue("the photo still opens", runBlocking { drafts.jpeg(again.photo!!) }.size > 1000)
    }

    @Test fun `another photo replaces the first, and removing it leaves the words`() {
        val vm = page()
        vm.onBody("Two photos")
        for (n in listOf("one.jpg", "two.jpg")) {
            val before = vm.state.value.photo
            val uri = picture(n)
            vm.onPhoto(uri)
            until("$n copied in") { pass(50); vm.state.value.photo.let { it != uri && it != before } && drafts.read()?.photo == vm.state.value.photo }
        }
        assertEquals("only the photo in use is kept", 1, photos().size)
        vm.removePhoto()
        assertEquals(0, photos().size)
        assertEquals("Two photos", drafts.read()?.body)
    }

    @Test fun `a post that could not be sent stays, and starting over clears it`() {
        val vm = page()
        vm.onBody("Lost keys near the jetty")
        vm.post()
        until("the error") { pass(50); vm.state.value.error != null }
        assertFalse(vm.state.value.posting)
        assertEquals("Lost keys near the jetty", vm.state.value.body)
        until("the draft") { pass(50); drafts.read() != null }
        vm.startOver()
        pass(600)
        assertNull(drafts.read())
        assertEquals("", page().state.value.body)
    }

    @Test fun `a file that is not a photo is refused in words`() {
        val vm = page()
        vm.onPhoto(Uri.fromFile(File(context.cacheDir, "note.txt").apply { writeText("not a photo") }))
        until("the message") { pass(50); vm.state.value.error != null }
        assertNull(vm.state.value.photo)
        assertNotNull(vm.state.value.error)
    }

    private val shop = com.minicoy.connect.data.model.Business(id = "b1", ownerId = "n1", kind = "shop", name = "Sample shop")
    private fun offer(id: String, hours: Long) = com.minicoy.connect.data.model.Offer(id, "b1", "Offer $id", endsAt = java.time.OffsetDateTime.now().plusHours(hours).toString())

    @Test fun `shops open from the saved list, without offers that have ended`() {
        cache.write("businesses", listOf(shop)); cache.write("offers", listOf(offer("on", 5), offer("over", -5)))
        val vm = com.minicoy.connect.ui.market.MarketHomeViewModel(com.minicoy.connect.data.MarketRepository(client, AppFront()), cache)
        assertFalse(vm.state.value.loading)
        until("the failure") { vm.state.value.error != null }
        assertEquals(listOf("Sample shop"), vm.state.value.businesses.map { it.name })
        assertEquals(listOf("on"), vm.state.value.offers.map { it.id })
        assertEquals("the saved list survives", 1, cache.read<List<com.minicoy.connect.data.model.Business>>("businesses")?.size)
    }

    @Test fun `a shop's page stays open with no signal, and closes once the shop is gone`() {
        cache.dir.mkdirs()
        val json = Json { encodeDefaults = true }
        File(cache.dir, "business-b1.json").writeText("""{"business":${json.encodeToString(shop)},"items":[],"offers":[]}""")
        val vm = com.minicoy.connect.ui.market.BusinessViewModel("b1", com.minicoy.connect.data.MarketRepository(client, AppFront()), cache)
        until("the no-signal strip") { vm.state.value.offline }
        assertEquals("Sample shop", vm.state.value.business?.name)
        assertFalse(vm.state.value.gone)
        signal = true
        until("the login") { AuthRepository(client).currentUserId() != null }
        vm.load()
        until("the page to close") { vm.state.value.gone }
        assertFalse(File(cache.dir, "business-b1.json").exists())
    }

    @Test fun `my profile opens from its saved copy, and only mine`() {
        val card = com.minicoy.connect.data.model.ProfileCard(id = "me", fullName = "Sample Islander")
        cache.dir.mkdirs()
        File(cache.dir, "my_profile.json").writeText("""{"card":${Json { encodeDefaults = true }.encodeToString(card)},"posts":[]}""")
        fun open(id: String) = com.minicoy.connect.ui.social.UserProfileViewModel(id, ProfileRepository(client), FeedRepository(client, AppFront()), cache)
        assertNull(open("other").state.value.card)
        val vm = open("me")
        until("the failure") { vm.state.value.error != null }
        assertEquals("Sample Islander", vm.state.value.card?.fullName)
    }

    /** The signal dropping while several things load at once must end in a message, never a crash. */
    @Test fun `losing the signal on the Island tab, in a chat and in a group shows a message`() {
        val crashes = java.util.concurrent.CopyOnWriteArrayList<Throwable>()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> crashes += e }
        try {
            signal = true
            until("the login") { AuthRepository(client).currentUserId() != null }
            signal = false   // signed in, then out of range
            // The library tries again a few times with pauses in between, so time has to pass here.
            val chats = com.minicoy.connect.data.ChatRepository(client, AppFront())
            val news = com.minicoy.connect.ui.news.NewsViewModel(com.minicoy.connect.data.AnnouncementRepository(client), cache)
            until("the Island tab's message") { pass(250); news.state.value.error != null && !news.state.value.initialLoading }
            val chat = com.minicoy.connect.ui.chat.ChatViewModel("c1", chats, FeedRepository(client, AppFront()), com.minicoy.connect.data.PresenceHub(client, chats))
            until("the chat's message") { pass(250); chat.state.value.error != null && !chat.state.value.loading }
            assertFalse("still open", chat.state.value.gone)
            val group = com.minicoy.connect.ui.chat.GroupInfoViewModel("c1", chats)
            until("the group's message") { pass(250); group.state.value.message != null }
            assertFalse(group.state.value.gone)
            assertEquals(emptyList<Throwable>(), crashes.toList())
        } finally { Thread.setDefaultUncaughtExceptionHandler(before) }
    }
}
