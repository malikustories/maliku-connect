package com.minicoy.connect.ui.auth

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.AuthRepository
import com.minicoy.connect.data.EmailNotConfirmedException
import com.minicoy.connect.data.toUserMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val name: String = "",
    val username: String = "",
    /** Null = fine (or not checked yet); otherwise why the username can't be used. */
    val usernameProblem: String? = null,
    val usernameChecking: Boolean = false,
    val usernameOk: Boolean = false,
    val code: String = "",
    val email: String = "",
    val birthdate: java.time.LocalDate? = null,
    val password: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    val resendCooldown: Int = 0,
)

/** One-off navigation events from the auth screens. */
sealed interface AuthEvent {
    data object GoCheckEmail : AuthEvent
    data object ResetEmailSent : AuthEvent
}

/** Same rule as the database: 3–20 of a-z 0-9 . _, starting and ending with a letter or number. */
private val USERNAME = Regex("^[a-z0-9][a-z0-9._]{1,18}[a-z0-9]$")
fun localUsernameProblem(u: String): String? = when {
    u.isEmpty() -> null
    u.length < 3 -> "At least 3 characters."
    u.length > 20 -> "At most 20 characters."
    !USERNAME.matches(u) || u.contains("..") || u.contains("__") || u.contains("._") || u.contains("_.") ->
        "Use lowercase letters, numbers, dots or underscores. Start and end with a letter or number."
    else -> null
}

class AuthViewModel(
    private val auth: AuthRepository,
    private val profiles: com.minicoy.connect.data.ProfileRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private val _event = MutableStateFlow<AuthEvent?>(null)
    val event: StateFlow<AuthEvent?> = _event.asStateFlow()

    fun consumeEvent() { _event.value = null }

    fun onName(v: String) = _state.update { it.copy(name = v, error = null) }
    fun onBirthdate(v: java.time.LocalDate) = _state.update { it.copy(birthdate = v, error = null) }
    fun onCode(v: String) = _state.update { it.copy(code = v.filter(Char::isDigit).take(10), error = null) }

    private var usernameJob: kotlinx.coroutines.Job? = null

    /** Lowercases as you type and checks availability on the server after a short pause. */
    fun onUsername(raw: String) {
        val v = raw.trim().trimStart('@').lowercase().filter { it.isLetterOrDigit() || it == '.' || it == '_' }.take(20)
        val local = localUsernameProblem(v)
        _state.update { it.copy(username = v, usernameProblem = local, usernameOk = false, usernameChecking = local == null && v.isNotEmpty(), error = null) }
        usernameJob?.cancel()
        if (local != null || v.isEmpty()) return
        usernameJob = viewModelScope.launch {
            delay(450)
            val problem = try { profiles.usernameProblem(v) } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null // offline: the server checks again on sign-up
            }
            _state.update { if (it.username == v) it.copy(usernameProblem = problem, usernameOk = problem == null, usernameChecking = false) else it }
        }
    }
    fun onEmail(v: String) = _state.update { it.copy(email = v.trim(), error = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, error = null) }
    fun clearMessages() = _state.update { it.copy(error = null, info = null) }

    private fun validEmail(email: String) = Patterns.EMAIL_ADDRESS.matcher(email).matches()

    fun signUp() {
        val s = _state.value
        val problem = when {
            s.name.isBlank() -> "Please enter your name."
            s.username.isEmpty() -> "Please choose a username."
            localUsernameProblem(s.username) != null -> localUsernameProblem(s.username)
            s.usernameProblem != null -> s.usernameProblem
            !validEmail(s.email) -> "Please enter a valid email address."
            com.minicoy.connect.ui.components.birthdateProblem(s.birthdate) != null -> com.minicoy.connect.ui.components.birthdateProblem(s.birthdate)
            s.password.length < 8 -> "Password must be at least 8 characters."
            else -> null
        }
        if (problem != null) { _state.update { it.copy(error = problem) }; return }
        launchAction {
            profiles.usernameProblem(s.username)?.let { throw IllegalStateException(it) }
            auth.signUp(s.name, s.username, s.email, s.password, s.birthdate?.toString())
            // If email confirmation is off, the session arrives and AppViewModel moves on by itself.
            if (auth.currentUserId() == null) {
                _event.value = AuthEvent.GoCheckEmail
                startCooldown()
            }
        }
    }

    fun signIn() {
        val s = _state.value
        val problem = when {
            !validEmail(s.email) -> "Please enter a valid email address."
            s.password.isEmpty() -> "Please enter your password."
            else -> null
        }
        if (problem != null) { _state.update { it.copy(error = problem) }; return }
        launchAction(onNotConfirmed = { _event.value = AuthEvent.GoCheckEmail }) {
            auth.signIn(s.email, s.password)
        }
    }

    /** From the "confirm your email" screen: log straight in with the password they just chose. */
    fun signInAfterConfirm() {
        val s = _state.value
        launchAction(onNotConfirmed = {
            _state.update { it.copy(error = "Your email isn't confirmed yet. Tap the link in the email first.") }
        }) {
            auth.signIn(s.email, s.password)
        }
    }

    /** Typed code from the confirmation email. On success the session starts and the app moves on. */
    fun verifyCode() {
        val s = _state.value
        if (s.code.length < 6) { _state.update { it.copy(error = "Enter the code from the email.") }; return }
        launchAction { auth.verifySignupCode(s.email, s.code) }
    }

    /** Code from the reset email: [onVerified] switches the app to "choose a new password". */
    fun verifyResetCode(onBeforeVerify: () -> Unit, onFailed: () -> Unit) {
        val s = _state.value
        if (s.code.length < 6) { _state.update { it.copy(error = "Enter the code from the email.") }; return }
        launchAction {
            onBeforeVerify()
            try {
                auth.verifyRecoveryCode(s.email, s.code)
            } catch (e: Exception) {
                onFailed()
                throw e
            }
        }
    }

    fun resendReset() {
        if (_state.value.resendCooldown > 0) return
        launchAction {
            auth.sendPasswordReset(_state.value.email)
            _state.update { it.copy(info = "We sent a new code. Check your inbox and spam folder.") }
            startCooldown()
        }
    }

    fun resendConfirmation() {
        if (_state.value.resendCooldown > 0) return
        launchAction {
            auth.resendConfirmation(_state.value.email)
            _state.update { it.copy(info = "Email sent again. Check your inbox and spam folder.") }
            startCooldown()
        }
    }

    fun sendPasswordReset() {
        val email = _state.value.email
        if (!validEmail(email)) { _state.update { it.copy(error = "Please enter a valid email address.") }; return }
        launchAction {
            auth.sendPasswordReset(email)
            _event.value = AuthEvent.ResetEmailSent
            startCooldown()
        }
    }

    private var cooldownJob: kotlinx.coroutines.Job? = null
    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (s in 60 downTo 0) {
                _state.update { it.copy(resendCooldown = s) }
                if (s > 0) delay(1000)
            }
        }
    }

    /** Continue with Google. Cancelling the account picker is not an error. */
    fun signInWithGoogle(activity: android.app.Activity) = launchAction {
        try { auth.signInWithGoogle(activity) } catch (_: com.minicoy.connect.data.GoogleCancelledException) { }
    }

    private fun launchAction(onNotConfirmed: (() -> Unit)? = null, block: suspend () -> Unit) {
        if (_state.value.loading) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, info = null) }
            try {
                block()
            } catch (e: EmailNotConfirmedException) {
                onNotConfirmed?.invoke() ?: _state.update { it.copy(error = e.toUserMessage()) }
            } catch (e: IllegalStateException) {
                _state.update { it.copy(error = e.message) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }
}

/** Separate tiny VM for the "set a new password" screen after a reset link. */
class NewPasswordViewModel(private val auth: AuthRepository) : ViewModel() {
    data class State(val password: String = "", val confirm: String = "", val loading: Boolean = false, val error: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun onPassword(v: String) = _state.update { it.copy(password = v, error = null) }
    fun onConfirm(v: String) = _state.update { it.copy(confirm = v, error = null) }

    fun save(onDone: () -> Unit) {
        val s = _state.value
        when {
            s.password.length < 8 -> { _state.update { it.copy(error = "Password must be at least 8 characters.") }; return }
            s.password != s.confirm -> { _state.update { it.copy(error = "The two passwords don't match.") }; return }
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                auth.updatePassword(s.password)
                onDone()
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }
}
