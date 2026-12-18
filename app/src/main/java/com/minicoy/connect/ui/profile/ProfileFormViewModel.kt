package com.minicoy.connect.ui.profile

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.ImageCompressor
import com.minicoy.connect.data.ProfileRepository
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.toUserMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileFormState(
    val fullName: String,
    val username: String,
    val originalUsername: String?,
    val usernameProblem: String? = null,
    val usernameChecking: Boolean = false,
    val usernameOk: Boolean = false,
    val coverUrl: String? = null,
    val pickedCover: Uri? = null,
    val village: String?,
    val bio: String,
    val avatarUrl: String?,
    val pickedPhoto: Uri? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val saved: Profile? = null,
    val birthdate: java.time.LocalDate? = null,
    val showBirthday: Boolean = false,
) {
    val canSave: Boolean get() = fullName.isNotBlank() && village != null && username.isNotEmpty() &&
        usernameProblem == null && !usernameChecking && !saving && com.minicoy.connect.ui.components.birthdateProblem(birthdate) == null
    val usernameChanged: Boolean get() = originalUsername != null && username != originalUsername
}

class ProfileFormViewModel(
    private val original: Profile,
    private val profiles: ProfileRepository,
    private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(
        ProfileFormState(
            fullName = original.fullName,
            username = original.username.orEmpty(),
            originalUsername = original.username,
            coverUrl = original.coverUrl,
            village = original.village,
            bio = original.bio.orEmpty(),
            avatarUrl = original.avatarUrl,
            birthdate = original.birthdate?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() },
            showBirthday = original.showBirthday,
        )
    )
    val state: StateFlow<ProfileFormState> = _state.asStateFlow()

    fun onName(v: String) = _state.update { it.copy(fullName = v, error = null) }
    fun onVillage(v: String) = _state.update { it.copy(village = v, error = null) }
    fun onBio(v: String) = _state.update { it.copy(bio = v, error = null) }
    fun onBirthdate(v: java.time.LocalDate) = _state.update { it.copy(birthdate = v, error = null) }
    fun onShowBirthday(v: Boolean) = _state.update { it.copy(showBirthday = v) }
    fun onPhoto(uri: Uri?) { if (uri != null) _state.update { it.copy(pickedPhoto = uri, error = null) } }
    fun onCover(uri: Uri?) { if (uri != null) _state.update { it.copy(pickedCover = uri, error = null) } }
    fun removeCover() = _state.update { it.copy(pickedCover = null, coverUrl = null) }

    private var usernameJob: kotlinx.coroutines.Job? = null

    fun onUsername(raw: String) {
        val v = raw.trim().trimStart('@').lowercase().filter { it.isLetterOrDigit() || it == '.' || it == '_' }.take(20)
        val local = com.minicoy.connect.ui.auth.localUsernameProblem(v)
        val same = v == original.username
        _state.update {
            it.copy(username = v, usernameProblem = local, usernameOk = same && v.isNotEmpty(),
                usernameChecking = local == null && v.isNotEmpty() && !same, error = null)
        }
        usernameJob?.cancel()
        if (local != null || v.isEmpty() || same) return
        usernameJob = viewModelScope.launch {
            kotlinx.coroutines.delay(450)
            val problem = try { profiles.usernameProblem(v) } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            }
            _state.update { if (it.username == v) it.copy(usernameProblem = problem, usernameOk = problem == null, usernameChecking = false) else it }
        }
    }

    fun save() {
        val s = _state.value
        if (!s.canSave) {
            _state.update {
                it.copy(error = when {
                    s.fullName.isBlank() -> "Please enter your name."
                    s.username.isEmpty() -> "Please choose a username."
                    s.usernameProblem != null -> s.usernameProblem
                    s.village == null -> "Please choose your village."
                    com.minicoy.connect.ui.components.birthdateProblem(s.birthdate) != null -> com.minicoy.connect.ui.components.birthdateProblem(s.birthdate)
                    else -> null
                })
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            try {
                val avatar = s.pickedPhoto?.let { uri ->
                    val jpeg = ImageCompressor.compress(appContext, uri, maxSide = 512)
                    profiles.uploadAvatar(original.id, jpeg)
                } ?: s.avatarUrl
                val cover = s.pickedCover?.let { uri ->
                    val jpeg = ImageCompressor.compress(appContext, uri, maxSide = 1280)
                    profiles.uploadCover(original.id, jpeg)
                } ?: s.coverUrl
                val updated = profiles.updateProfile(original.id, s.fullName, s.username, s.village!!, s.bio, avatar, cover,
                    birthdate = s.birthdate?.takeIf { it.toString() != original.birthdate?.take(10) }?.toString(), showBirthday = s.showBirthday)
                _state.update { it.copy(saved = updated, avatarUrl = updated.avatarUrl, coverUrl = updated.coverUrl, pickedPhoto = null, pickedCover = null) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(saving = false) }
            }
        }
    }
}
