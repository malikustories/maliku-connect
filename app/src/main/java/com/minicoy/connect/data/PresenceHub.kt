package com.minicoy.connect.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.realtime.track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Who is in the app right now ("online"), over a private presence channel only signed-in people can
 * join. While the app is open it also stamps last_seen_at, so others see "last seen" after we leave.
 * Started when the app comes to the foreground, stopped when it goes to the background.
 */
class PresenceHub(private val supabase: SupabaseClient, private val chats: ChatRepository) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _online = MutableStateFlow<Set<String>>(emptySet())
    val online: StateFlow<Set<String>> = _online.asStateFlow()

    private var job: Job? = null

    @Serializable
    private data class Here(@SerialName("user_id") val userId: String)

    fun start() {
        val me = supabase.auth.currentUserOrNull()?.id ?: return
        if (job?.isActive == true) return
        job = scope.launch {
            var channel: RealtimeChannel? = null
            try {
                val ch = supabase.channel("presence:online") {
                    isPrivate = true
                    presence { key = me }
                }
                channel = ch
                launch {
                    ch.presenceChangeFlow().collect { action ->
                        _online.update { (it + action.joins.keys) - action.leaves.keys }
                    }
                }
                ch.subscribe(blockUntilSubscribed = true)
                ch.track(Here(me))
                // Last seen while active, roughly once a minute.
                while (isActive) {
                    chats.touchLastSeen()
                    delay(60_000)
                }
            } catch (_: Exception) {
                // Presence is best-effort: chats work without it.
            } finally {
                withContext(NonCancellable) {
                    chats.touchLastSeen()
                    channel?.let { runCatching { supabase.realtime.removeChannel(it) } }
                    _online.value = emptySet()
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}
