package com.minicoy.connect.data

import android.app.Activity
import android.app.Application
import android.os.Bundle
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.realtime
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Whether the app is in front. Live links to the server cost battery, so they are only held while it
 * is: they close shortly after the app is left and open again when it comes back. Messages in
 * between still arrive as notifications, which don't need these links.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppFront(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : Application.ActivityLifecycleCallbacks {

    private val screens = MutableStateFlow(0)

    /** True at once when the app opens; false only after a short grace, so a quick look elsewhere changes nothing. */
    val live: StateFlow<Boolean> = screens.map { it > 0 }.distinctUntilChanged()
        .transformLatest { open -> if (!open) delay(GRACE); emit(open) }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** Waits, if need be, until the app is in front. */
    suspend fun await() { live.first { it } }

    /**
     * A flow fed by [open] while the app is in front. It's run anew each time the app comes back,
     * then with `again` set, so that it can also report what was missed.
     */
    fun <T> link(open: suspend ProducerScope<T>.(again: Boolean) -> Unit): Flow<T> = flow {
        var opened = false
        emitAll(live.flatMapLatest { on ->
            if (!on) emptyFlow() else channelFlow { val again = opened; opened = true; open(again) }
        })
    }

    /**
     * After a network drop the library connects again by itself, even with nothing left to listen
     * to. While the app is away, close that connection too.
     */
    fun closeWhenAway(realtime: Realtime): Job = scope.launch {
        combine(live, realtime.status) { on, status -> !on && status == Realtime.Status.CONNECTED }.collectLatest { stray ->
            if (!stray) return@collectLatest
            delay(EMPTY_AFTER * 2)
            if (realtime.subscriptions.isEmpty()) realtime.disconnect()
        }
    }

    override fun onActivityStarted(activity: Activity) = screens.update { it + 1 }
    override fun onActivityStopped(activity: Activity) = screens.update { (it - 1).coerceAtLeast(0) }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    companion object {
        private val GRACE = 10.seconds
        /** How long the connection itself stays open once the last live link is closed. */
        val EMPTY_AFTER = 5.seconds
    }
}

/**
 * Joins [channel] and holds it until cancelled. When this is a return ([again]), [missed] runs as
 * soon as the channel is live: from then on nothing is lost, so what it reloads is complete.
 */
internal suspend fun SupabaseClient.hold(channel: RealtimeChannel, again: Boolean, missed: suspend () -> Unit) {
    try {
        channel.subscribe()
        if (again) {
            channel.status.first { it == RealtimeChannel.Status.SUBSCRIBED }
            missed()
        }
        awaitCancellation()
    } finally {
        withContext(NonCancellable) { runCatching { realtime.removeChannel(channel) } }
    }
}
