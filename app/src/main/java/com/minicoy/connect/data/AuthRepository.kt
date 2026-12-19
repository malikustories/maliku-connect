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

    /**
     * Continue with Google: Android's account picker gives a Google ID token, which Supabase checks
     * with Google and turns into a session. No email is sent; Google has already verified the address.
     * A random nonce (hashed for Google, raw for Supabase) stops a captured token being replayed.
     */
    suspend fun signInWithGoogle(activity: android.app.Activity) {
        val clientId = com.minicoy.connect.BuildConfig.GOOGLE_WEB_CLIENT_ID
        if (clientId.isBlank()) throw GoogleNotReadyException()
        val rawNonce = java.util.UUID.randomUUID().toString()
        val hashed = java.security.MessageDigest.getInstance("SHA-256").digest(rawNonce.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val option = com.google.android.libraries.identity.googleid.GetGoogleIdOption.Builder()
            .setServerClientId(clientId)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .setNonce(hashed)
            .build()
        val request = androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = try {
            androidx.credentials.CredentialManager.create(activity).getCredential(activity, request)
        } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
            throw GoogleCancelledException()
        } catch (e: androidx.credentials.exceptions.NoCredentialException) {
            throw GoogleNoAccountException()
        }
        val cred = result.credential
        if (cred !is androidx.credentials.CustomCredential ||
            cred.type != com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) throw GoogleNoAccountException()
        val google = com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(cred.data)
        supabase.auth.signInWith(io.github.jan.supabase.auth.providers.builtin.IDToken) {
            idToken = google.idToken
            provider = io.github.jan.supabase.auth.providers.Google
            nonce = rawNonce
        }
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
