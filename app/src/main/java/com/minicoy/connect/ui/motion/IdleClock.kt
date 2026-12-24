package com.minicoy.connect.ui.motion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay

/**
 * The beat all background motion moves on, about 30 times a second. Beats are counted on the
 * screen's own clock, so every scene lands on the same frame and the screen is redrawn once for all
 * of them. Scenes keeping their own time would each cause redraws of their own.
 */
internal class Beat(private val clock: () -> Long = System::nanoTime) {
    private var last = Long.MIN_VALUE

    /** True once for each beat. */
    fun due(now: Long): Boolean {
        val n = now / NANOS
        if (n == last) return false
        last = n
        if (n != Grid.beat) { Grid.beat = n; Grid.frame = now }
        // Too late for this beat's frame. Joining in now would cost a redraw of its own, and slow work
        // could keep it late for good, so it waits for the next one.
        return Grid.frame == now
    }

    /**
     * Rests until just before the next beat, so the phone isn't woken for the frames between. Goes by
     * the clock, not by when the last beat's work was finished, so slow work doesn't make a scene late.
     */
    suspend fun rest(pause: suspend (millis: Long) -> Unit = { delay(it) }) {
        if (last != Long.MIN_VALUE) pauseUntil((last + 1) * NANOS - WAKE_EARLY, pause)
    }

    /**
     * Rests until just before the frame that follows the beat at [now]. For pictures that reach the
     * screen one frame after they are handed over: they then arrive with everything else.
     */
    suspend fun restBeforeShowing(now: Long, pause: suspend (millis: Long) -> Unit) = pauseUntil(now + NANOS - SHOW_EARLY, pause)

    private suspend fun pauseUntil(time: Long, pause: suspend (millis: Long) -> Unit) {
        val millis = ((time - clock()) / 1_000_000L).coerceAtMost(NANOS / 1_000_000L)
        if (millis > 0) pause(millis)
    }

    /**
     * Rests, then runs [onBeat] inside the next beat's frame. Anything changed there is drawn in that
     * same frame; changed any later, it would need another one.
     */
    suspend fun next(onBeat: (now: Long) -> Unit) {
        rest()
        do { val hit = withFrameNanos { now -> due(now).also { if (it) onBeat(now) } } } while (!hit)
    }

    /** The one frame each beat falls on: whichever scene sees a new beat first sets it. Main thread only. */
    private object Grid { var beat = Long.MIN_VALUE; var frame = 0L }

    private companion object {
        const val NANOS = 33_333_333L
        /** Early enough never to miss the beat's own frame. */
        const val WAKE_EARLY = 5_000_000L
        /** After the frame before the beat's (they are 7 to 17 ms apart), with time to hand the picture over. */
        const val SHOW_EARLY = 6_000_000L
    }
}

/**
 * True when background motion should stand still: the phone's "Remove animations" setting is on, or
 * Battery Saver is. Only for things that move by themselves. What answers a finger keeps moving in
 * Battery Saver and goes by [rememberReduceMotion].
 */
val LocalAmbientStill = compositionLocalOf { false }

@Composable
private fun rememberBatterySaver(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    var on by remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context, power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { on = power?.isPowerSaveMode == true }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return on
}

/**
 * One shared, slow clock for the app's ambient motion (idle icons, village emblems, empty states).
 *
 * - It only ticks while something on screen is subscribed, so a screen without idle motion
 *   costs nothing.
 * - It ticks on the [Beat]: plenty for gentle loops, and a quarter of the work on a 120 Hz screen.
 * - It stops while the app is in the background and while [LocalAmbientStill] is true.
 * - Readers use the value inside draw or graphicsLayer blocks, so ticking redraws without
 *   recomposing anything.
 */
class IdleClock internal constructor() {
    internal val seconds = mutableFloatStateOf(0f)
    internal var subscribers by mutableIntStateOf(0)
    val time: State<Float> get() = seconds
}

val LocalIdleClock = staticCompositionLocalOf { IdleClock() }

/** Put once near the root of the UI. */
@Composable
fun ProvideIdleClock(content: @Composable () -> Unit) {
    val clock = remember { IdleClock() }
    val saver = rememberBatterySaver()
    val still = rememberReduceMotion() || saver
    IdleClockDriver(clock, still)
    CompositionLocalProvider(LocalIdleClock provides clock, LocalAmbientStill provides still, content = content)
}

@Composable
private fun IdleClockDriver(clock: IdleClock, still: Boolean) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val running = clock.subscribers > 0 && state.isAtLeast(Lifecycle.State.RESUMED) && !still
    if (running) LaunchedEffect(Unit) {
        val base = clock.seconds.floatValue
        val beat = Beat()
        var start = 0L
        while (true) beat.next { now ->
            if (start == 0L) start = now
            clock.seconds.floatValue = base + (now - start) / 1_000_000_000f
        }
    }
}

/** Seconds on the shared idle clock. Subscribes while this composable is on screen. */
@Composable
fun rememberIdleTime(): State<Float> {
    val clock = LocalIdleClock.current
    DisposableEffect(clock) {
        clock.subscribers++
        onDispose { clock.subscribers-- }
    }
    return clock.time
}
