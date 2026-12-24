package com.minicoy.connect

import androidx.compose.runtime.BroadcastFrameClock
import com.minicoy.connect.data.AppFront
import com.minicoy.connect.data.model.ChatMessage
import com.minicoy.connect.ui.chat.UiMessage
import com.minicoy.connect.ui.chat.caughtUp
import com.minicoy.connect.ui.motion.Beat
import com.minicoy.connect.ui.motion.Toy
import com.minicoy.connect.ui.motion.ToyKind
import com.minicoy.connect.ui.motion.ToyWorld
import com.minicoy.connect.ui.three.Spin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What keeps the app easy on the battery, and that nothing gets lost because of it. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class BatteryTest {

    /**
     * Counts the frames in which anything changed, over three seconds, with scenes that started at
     * different moments and take [work] milliseconds after each beat to get the next picture ready.
     */
    private fun redraws(hertz: Int, work: Long) {
        val frames = HashSet<Long>()
        var woken = 0
        val each = IntArray(3)
        runTest {
            val clock = BroadcastFrameClock()
            repeat(3) { i ->
                backgroundScope.launch(clock) {
                    delay(i * 13L)
                    val beat = Beat { testScheduler.currentTime * 1_000_000 }
                    while (true) { beat.next { now -> frames += now; each[i]++ }; delay(work * i) }
                }
            }
            val gap = 1_000_000_000L / hertz
            var sent = 0L
            repeat(hertz * 3) {
                advanceTimeBy((sent + gap) / 1_000_000 - sent / 1_000_000); runCurrent()
                sent += gap
                if (clock.hasAwaiters) woken++
                clock.sendFrame(sent); runCurrent()
            }
        }
        assertTrue("$hertz Hz: ${frames.size} redraws in 3 s for scenes with ${each.toList()}", frames.size in 84..93)
        assertTrue("$hertz Hz: every scene moves: ${each.toList()}", each.all { it in 84..92 })
        assertTrue("$hertz Hz: rests between beats, woken for $woken of ${hertz * 3} frames", woken <= 186)
    }

    @Test fun `all background scenes share about 30 redraws a second`() = listOf(60, 90, 120, 144).forEach { redraws(it, 0) }

    @Test fun `scenes with slow work stay on the shared redraws`() = listOf(60, 90, 120, 144).forEach { redraws(it, 11) }

    @Test fun `a 3D object nobody touched stands still at once in Battery Saver`() {
        val fresh = Spin()
        val start = fresh.yaw
        repeat(30) { fresh.step(0.033f, still = true) }
        assertEquals("opened in Battery Saver", start, fresh.yaw, 0f)

        val turning = Spin()
        repeat(30) { turning.step(0.033f, still = false) }
        val at = turning.yaw
        assertTrue("drifts normally", at > start)
        turning.step(0.033f, still = true)
        assertEquals("Battery Saver turned on while it drifts", at, turning.yaw, 0f)
        repeat(30) { turning.step(0.033f, still = false) }
        assertTrue("drifts again afterwards", turning.yaw > at)
    }

    @Test fun `a pushed 3D object still turns in Battery Saver and then rests completely`() {
        val pushes = listOf<Spin.() -> Unit>({ poke() }, { drag(200f, 120f, 1000f); fling(4000f, 1000f) })
        for (push in pushes) {
            val spin = Spin()
            spin.push()
            val before = spin.yaw
            repeat(10) { spin.step(0.033f, still = true) }
            assertTrue("answers the finger", spin.yaw > before + 0.1f)
            repeat(150) { spin.step(0.033f, still = true) }
            val rest = Triple(spin.yaw, spin.pitch, spin.hop)
            repeat(30) { spin.step(0.033f, still = true) }
            assertEquals("at rest after five seconds", rest, Triple(spin.yaw, spin.pitch, spin.hop))
        }
    }

    @Test fun `a finger on a 3D object wakes it at once`() = runTest {
        val spin = Spin()
        var woke = -1L
        val nap = backgroundScope.launch { spin.nap(1000); woke = testScheduler.currentTime }
        advanceTimeBy(5); runCurrent()
        assertEquals(-1L, woke)
        spin.held = true; runCurrent()
        assertEquals(5L, woke)
        nap.join()
        spin.held = false
        val slept = testScheduler.currentTime
        spin.nap(28)
        assertEquals("sleeps through when nobody touches it", 28L, testScheduler.currentTime - slept)
    }

    @Test fun `live link closes after leaving and reports a return`() = runTest {
        val front = AppFront(backgroundScope)
        val activity = Robolectric.buildActivity(android.app.Activity::class.java).get()
        val seen = ArrayList<String>()
        backgroundScope.launch {
            front.link<String> { again ->
                send(if (again) "back" else "open")
                try { awaitCancellation() } finally { seen += "closed" }
            }.collect { seen += it }
        }
        runCurrent()
        assertEquals("nothing is held before the app opens", emptyList<String>(), seen)
        front.onActivityStarted(activity); runCurrent()
        assertEquals(listOf("open"), seen)

        // A quick look at something else, or turning the phone.
        front.onActivityStopped(activity); advanceTimeBy(8_000); front.onActivityStarted(activity); advanceTimeBy(20_000); runCurrent()
        assertEquals(listOf("open"), seen)

        front.onActivityStopped(activity); advanceTimeBy(10_500); runCurrent()
        assertEquals(listOf("open", "closed"), seen)
        assertFalse(front.live.value)

        front.onActivityStarted(activity); runCurrent()
        assertEquals(listOf("open", "closed", "back"), seen)
    }

    private fun msg(n: Int, body: String = "m$n") = ChatMessage("id-%03d".format(n), "chat", "someone", body, java.time.Instant.ofEpochSecond(1_700_000_000L + n).toString())
    private fun List<UiMessage>.ids() = map { it.msg.id.removePrefix("id-").trimStart('0') }
    private fun shown(r: IntRange) = r.map { UiMessage(msg(it)) }

    @Test fun `catching up adds, edits and removes without losing older pages`() {
        val before = shown(1..20)
        // Away: 18 was unsent, 19 edited, 21 and 22 arrived. The newest page holds ten.
        val page = (listOf(12, 13, 14, 15, 16, 17, 19, 20, 21, 22)).map { if (it == 19) msg(19, "edited") else msg(it) }.reversed()
        val now = before.caughtUp(page, before.map { it.msg.id }.toSet(), 10)
        assertEquals(((1..17) + (19..22)).map { "$it" }, now.ids())
        assertEquals("edited", now.first { it.msg.id == "id-019" }.msg.body)
    }

    @Test fun `catching up keeps what is being sent and what arrives meanwhile`() {
        val before = shown(1..5)
        val had = before.map { it.msg.id }.toSet()
        val sending = UiMessage(ChatMessage("local-1", "chat", "me", "hi", java.time.Instant.ofEpochSecond(1_700_000_050L).toString()), pending = true)
        val now = (before + UiMessage(msg(7)) + sending).caughtUp((1..6).map { msg(it) }, had, 10)
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "local-1"), now.ids())
    }

    @Test fun `after very many new messages the chat starts from the newest without a hole`() {
        val before = shown(1..20)
        val now = before.caughtUp((41..50).map { msg(it) }, before.map { it.msg.id }.toSet(), 10)
        assertEquals((41..50).map { "$it" }, now.ids())
    }

    @Test fun `toys settle, and fall when let go`() {
        val world = ToyWorld(360f, 300f)
        world.floor = { 293f }
        ToyKind.entries.forEachIndexed { i, k -> world.toys += Toy(k, 40f + i * 55f, -40f - i * 58f, 16f) }
        assertFalse(world.calm)
        var t = 0f
        while (!world.calm && t < 30f) { world.step(1f / 30f); t += 1f / 30f }
        assertTrue("came to rest after $t s", world.calm)
        assertFalse(world.lively)

        val toy = world.grab(world.toys[0].x, world.toys[0].y)!!
        assertTrue(world.lively)
        world.drag(toy, toy.x, 120f); repeat(40) { world.step(1f / 60f) }
        world.release(toy)
        assertFalse("still in the air", world.calm)
        repeat(30 * 30) { world.step(1f / 30f) }
        assertTrue(world.calm)
        assertTrue("back on the sand: ${toy.y}", toy.y > 230f)
    }
}
