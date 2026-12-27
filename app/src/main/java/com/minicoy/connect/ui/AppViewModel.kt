package com.minicoy.connect.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.AuthRepository
import com.minicoy.connect.data.OfflineCache
import com.minicoy.connect.data.ProfileRepository
import com.minicoy.connect.data.SavedUser
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.toUserMessage
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AppState {
    data object Loading : AppState
    data object SignedOut : AppState
    data object SetNewPassword : AppState
    data class LoadFailed(val message: String) : AppState
    data class NeedsProfile(val profile: Profile) : AppState
    /** [saved]: opened from this phone's saved copy because the server hasn't answered yet. */
    data class Ready(val profile: Profile, val saved: Boolean = false) : AppState
}

/**
 * Decides what the whole app shows: onboarding, profile setup or the main tabs.
 * Driven by the Supabase session plus the user's profile row.
 */
class AppViewModel(
    private val auth: AuthRepository,
    private val profiles: ProfileRepository,
    private val onSignedOut: () -> Unit = {},
    private val beforeSignOut: suspend () -> Unit = {},
    private val cache: OfflineCache? = null,
    /** Waits until the app is in front, so nothing is retried in the background. */
    private val whenInFront: suspend () -> Unit = {},
) : ViewModel() {

    /** A screen to open from a tapped notification: (route, id). Consumed by the tabs once shown. */
    private val _pendingOpen = MutableStateFlow<Pair<String, String>?>(null)
    val pendingOpen: StateFlow<Pair<String, String>?> = _pendingOpen.asStateFlow()
    fun openFromNotification(route: String?, id: String?) { if (route != null) _pendingOpen.value = route to (id ?: "") }
    fun notificationOpened() { _pendingOpen.value = null }

    private val _state = MutableStateFlow<AppState>(AppState.Loading)
    val state: StateFlow<AppState> = _state.asStateFlow()

    /** Set when the app was opened from a password-reset email link. */
    private var recoveryPending = false
    private var loadJob: Job? = null
    private var liveJob: Job? = null

    init {
        // Very weak signal: rather than keep people waiting, show what's saved and carry on trying.
        viewModelScope.launch { delay(PATIENCE); if (_state.value is AppState.Loading) openSaved() }
        viewModelScope.launch {
            auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Initializing -> _state.value = AppState.Loading
                    is SessionStatus.NotAuthenticated -> {
                        SavedUser.id = null
                        onSignedOut()
                        recoveryPending = false
                        _state.value = AppState.SignedOut
                    }
                    is SessionStatus.Authenticated -> {
                        if (recoveryPending) _state.value = AppState.SetNewPassword
                        else when (val s = _state.value) {
                            is AppState.Ready -> if (s.saved) refreshProfile()
                            else -> loadProfile()
                        }
                    }
                    // No signal to renew the login: keep showing the app, or open it from what's saved.
                    is SessionStatus.RefreshFailure -> if (_state.value is AppState.Loading && !openSaved()) noConnection()
                }
            }
        }
    }

    fun onPasswordRecoveryLink() {
        recoveryPending = true
    }

    fun cancelRecovery() {
        recoveryPending = false
    }

    /**
     * Quietly re-reads my profile (role, suspension, privacy) without leaving the current screen,
     * so changes made by staff or on another phone show up when the app comes back to the front.
     */
    fun refreshProfile() {
        val current = _state.value as? AppState.Ready ?: return
        viewModelScope.launch { reread(current.profile.id) }
    }

    private suspend fun reread(id: String) {
        // The saved copy turned out to be somebody else's: drop it and open my own.
        val me = auth.currentUserId()
        if (me != null && me != id) { cache?.clear(); loadProfile(); return }
        val fresh = try { profiles.getProfile(id) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: return
        _state.update { if (it is AppState.Ready) AppState.Ready(fresh) else it }
        if (_state.value is AppState.Ready) remember(fresh)   // not if I signed out meanwhile
    }

    private fun remember(profile: Profile) {
        SavedUser.id = profile.id
        if (profile.isComplete) cache?.write(ME, profile)
    }

    private fun noConnection() { _state.value = AppState.LoadFailed("No connection to the island server. Check your internet and try again.") }

    /** Opens the app with my saved profile, if there is one, and keeps trying for the real thing. */
    private fun openSaved(): Boolean {
        if (recoveryPending) return false
        val me = cache?.read<Profile>(ME)?.takeIf { it.isComplete && (auth.currentUserId() ?: it.id) == it.id } ?: return false
        SavedUser.id = me.id
        _state.value = AppState.Ready(me, saved = true)
        if (liveJob?.isActive != true) liveJob = viewModelScope.launch {
            var wait = 5_000L
            while ((_state.value as? AppState.Ready)?.saved == true) {
                delay(wait); wait = (wait * 2).coerceAtMost(60_000L)
                whenInFront()
                if ((_state.value as? AppState.Ready)?.saved == true) reread(me.id)
            }
        }
        return true
    }

    fun onPasswordUpdated() {
        recoveryPending = false
        loadProfile()
    }

    fun retry() = loadProfile()

    fun loadProfile() {
        val userId = auth.currentUserId() ?: run {
            // "Try again" while the login still can't be renewed is not the same as being signed out.
            if (auth.sessionStatus.value is SessionStatus.RefreshFailure) { if (!openSaved()) noConnection() }
            else _state.value = AppState.SignedOut
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.value = AppState.Loading
            try {
                val profile = profiles.getProfile(userId) ?: Profile(id = userId)
                remember(profile)
                _state.value = if (profile.isComplete) AppState.Ready(profile) else AppState.NeedsProfile(profile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value !is AppState.Ready && !openSaved()) _state.value = AppState.LoadFailed(e.toUserMessage())
            }
        }
    }

    /** Called after setup or editing so the whole app sees the new profile at once. */
    fun onProfileSaved(profile: Profile) {
        _state.update { AppState.Ready(profile) }
        remember(profile)
    }

    /** [everywhere] also ends the sessions on my other phones. */
    fun signOut(everywhere: Boolean = false) {
        viewModelScope.launch {
            // Stop this phone getting the account's notifications before the session ends.
            runCatching { beforeSignOut() }
            try { auth.signOut(everywhere) } catch (_: Exception) {
                // Offline: at least end the session on this phone.
                if (everywhere) runCatching { auth.signOut(false) }
            }
        }
    }

    private companion object {
        const val ME = "me"
        const val PATIENCE = 6_000L
    }
}
