package com.minicoy.connect

import android.media.MediaPlayer
import com.minicoy.connect.ui.chat.VoicePlayer
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

/** Voice notes in chat, against Android's own rules about what a player may be asked before it is ready. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class VoicePlayerTest {
    private val url = "https://example.test/note.m4a"
    private val other = "https://example.test/other.m4a"

    @Before fun prepare() {
        // 4 seconds long, and 300 ms before the network has delivered enough to start.
        listOf(url, other).forEach { ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(it), ShadowMediaPlayer.MediaInfo(4000, 300)) }
        ShadowMediaPlayer.setCreateListener { _: MediaPlayer, shadow: ShadowMediaPlayer -> shadow.setInvalidStateBehavior(ShadowMediaPlayer.InvalidStateBehavior.EMULATE) }
    }

    @After fun clean() = ShadowMediaPlayer.resetStaticState()

    /** What the chat bubble does: asks for progress on every frame while its note is the current one. */
    private fun VoicePlayer.frames(millis: Int, path: String) {
        var t = 0
        while (t < millis) { if (playingPath == path) tick(); shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); t += 16 }
    }

    @Test fun `plays while the bubble watches its progress`() {
        val p = VoicePlayer()
        val from = android.os.SystemClock.uptimeMillis()
        p.toggle("a", url)
        p.frames(1500, "a")
        // Measured on the test's own clock: it runs faster once a test with screens has gone before.
        val played = android.os.SystemClock.uptimeMillis() - from - 300
        println("voice test: ${played} ms played, progress ${p.progress}")
        assertEquals("a", p.playingPath)
        assertTrue("should be playing", p.isPlaying("a"))
        assertTrue("part way through: $played ms", played in 1000..3500)
        assertEquals("progress follows the note", played / 4000f, p.progress, 0.02f)
        p.frames(4000, "a")
        assertNull("ends by itself", p.playingPath)
    }

    @Test fun `pauses and carries on`() {
        val p = VoicePlayer()
        p.toggle("a", url); p.frames(1000, "a")
        p.toggle("a", url); p.frames(200, "a")
        assertEquals(false, p.isPlaying("a")); assertEquals("a", p.playingPath)
        p.toggle("a", url); p.frames(200, "a")
        assertTrue(p.isPlaying("a"))
    }

    @Test fun `plays again after the app was in the background`() {
        val p = VoicePlayer()
        p.toggle("a", url); p.frames(1000, "a")
        p.release()
        p.toggle("a", url); p.frames(1000, "a")
        assertTrue("same note plays after coming back", p.isPlaying("a"))
    }

    @Test fun `another note takes over`() {
        val p = VoicePlayer()
        p.toggle("a", url); p.frames(1000, "a")
        p.toggle("b", other); p.frames(1000, "b")
        assertTrue(p.isPlaying("b")); assertEquals(false, p.isPlaying("a"))
        ShadowLooper.idleMainLooper()
    }
}
