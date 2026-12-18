package com.minicoy.connect.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.AuthRepository
import com.minicoy.connect.data.ProfileRepository
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.toUserMessage
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.Job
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
    data class Ready(val profile: Profile) : AppState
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

    init {
        viewModelScope.launch {
            auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Initializing -> _state.value = AppState.Loading
                    is SessionStatus.NotAuthenticated -> {
                        onSignedOut()
                        recoveryPending = false
                        _state.value = AppState.SignedOut
                    }
                    is SessionStatus.Authenticated -> {
                        if (recoveryPending) _state.value = AppState.SetNewPassword
                        else if (_state.value !is AppState.Ready) loadProfile()
                    }
                    // Offline refresh failure: keep showing the app if we already had it.
                    is SessionStatus.RefreshFailure -> if (_state.value is AppState.Loading) {
                        _state.value = AppState.LoadFailed("No connection to the island server. Check your internet and try again.")
                    }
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
        viewModelScope.launch {
            val fresh = try { profiles.getProfile(current.profile.id) } catch (_: Exception) { null } ?: return@launch
            _state.update { if (it is AppState.Ready) AppState.Ready(fresh) else it }
        }
    }

    fun onPasswordUpdated() {
        recoveryPending = false
        loadProfile()
    }

    fun retry() = loadProfile()

    fun loadProfile() {
        val userId = auth.currentUserId() ?: run { _state.value = AppState.SignedOut; return }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.value = AppState.Loading
            _state.value = try {
                val profile = profiles.getProfile(userId) ?: Profile(id = userId)
                if (profile.isComplete) AppState.Ready(profile) else AppState.NeedsProfile(profile)
            } catch (e: Exception) {
                AppState.LoadFailed(e.toUserMessage())
            }
        }
    }

    /** Called after setup or editing so the whole app sees the new profile at once. */
    fun onProfileSaved(profile: Profile) {
        _state.update { AppState.Ready(profile) }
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
}
