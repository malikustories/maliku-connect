package com.minicoy.connect.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Email + password accounts. Verification is always done by Supabase on the server: either the
 * 6-digit code from the email (typed in the app) or the link in the same email.
 */
class AuthRepository(private val supabase: SupabaseClient) {

    val sessionStatus: StateFlow<SessionStatus> get() = supabase.auth.sessionStatus

    fun currentUserId(): String? = supabase.auth.currentUserOrNull()?.id

    /** Only ever shown to the account owner (Settings → Account), never on a public profile. */
    fun currentEmail(): String? = supabase.auth.currentUserOrNull()?.email

    /**
     * Creates the account. With email confirmation on, no session is returned until the code is
     * entered or the link is tapped. The username is checked again by the database.
     */
    suspend fun signUp(name: String, username: String, email: String, password: String, birthdate: String? = null) {
        val user = supabase.auth.signUpWith(Email, redirectUrl = REDIRECT_CONFIRM) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject {
                put("full_name", name.trim())
                put("username", username.trim().trimStart('@').lowercase())
                if (birthdate != null) put("birthdate", birthdate)
            }
        }
        // Supabase answers a sign-up for an already-confirmed email with a user that has no
        // identities (so nobody can probe for accounts). Tell the real owner what to do instead.
        if (user != null && user.identities?.isEmpty() == true) throw AccountExistsException()
    }

    suspend fun signIn(email: String, password: String) {
        try {
            supabase.auth.signInWith(Email) {
                this.email = email.trim()
                this.password = password
            }
        } catch (e: AuthRestException) {
            if (e.errorCode == AuthErrorCode.EmailNotConfirmed) throw EmailNotConfirmedException()
            throw e
        }
    }

    /** The code from the "confirm your email" message. Signs the user in on success. */
    suspend fun verifySignupCode(email: String, code: String) {
        supabase.auth.verifyEmailOtp(OtpType.Email.EMAIL, email.trim(), code.trim())
    }

    suspend fun resendConfirmation(email: String) {
        supabase.auth.resendEmail(OtpType.Email.SIGNUP, email.trim(), redirectUrl = REDIRECT_CONFIRM)
    }

    suspend fun sendPasswordReset(email: String) {
        supabase.auth.resetPasswordForEmail(email.trim(), redirectUrl = REDIRECT_RESET)
    }

    /** The code from the password-reset email. Signs in so the new password can be set. */
    suspend fun verifyRecoveryCode(email: String, code: String) {
        supabase.auth.verifyEmailOtp(OtpType.Email.RECOVERY, email.trim(), code.trim())
    }

    suspend fun updatePassword(newPassword: String) {
        supabase.auth.updateUser { password = newPassword }
    }

    /** Changing a password while signed in: prove the current one first. */
    suspend fun changePassword(current: String, newPassword: String) {
        val email = currentEmail() ?: error("Not signed in")
        try {
            supabase.auth.signInWith(Email) { this.email = email; password = current }
        } catch (e: AuthRestException) {
            if (e.errorCode == AuthErrorCode.InvalidCredentials) throw WrongPasswordException()
            throw e
        }
        supabase.auth.updateUser { password = newPassword }
    }

    suspend fun signOut(everywhere: Boolean = false) {
        supabase.auth.signOut(if (everywhere) SignOutScope.GLOBAL else SignOutScope.LOCAL)
    }

    companion object {
        const val SCHEME = "minicoy"
        const val HOST = "login-callback"
        const val RESET_PATH = "/reset"
        const val REDIRECT_CONFIRM = "$SCHEME://$HOST"
        const val REDIRECT_RESET = "$SCHEME://$HOST$RESET_PATH"
    }
}

class WrongPasswordException : Exception("Current password is incorrect")
