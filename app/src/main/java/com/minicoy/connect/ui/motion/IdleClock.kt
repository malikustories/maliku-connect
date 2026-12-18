package com.minicoy.connect.ui.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/**
 * One shared, slow clock for the app's ambient motion (idle icons, empty-state illustrations).
 *
 * - It only ticks while something on screen is subscribed, so a screen without idle motion
 *   costs nothing.
 * - It ticks at ~30 fps: plenty for gentle loops, and half the work of a full-rate loop.
 * - It stops while the app is in the background and when "Remove animations" is on.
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
    IdleClockDriver(clock)
    CompositionLocalProvider(LocalIdleClock provides clock, content = content)
}

@Composable
private fun IdleClockDriver(clock: IdleClock) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val running = clock.subscribers > 0 && state.isAtLeast(Lifecycle.State.RESUMED) && !rememberReduceMotion()
    if (running) LaunchedEffect(Unit) {
        val base = clock.seconds.floatValue
        val start = withFrameNanos { it }
        var last = 0L
        while (true) withFrameNanos { now ->
            if (now - last >= FRAME_NANOS) {
                last = now
                clock.seconds.floatValue = base + (now - start) / 1_000_000_000f
            }
        }
    }
}

private const val FRAME_NANOS = 33_000_000L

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
