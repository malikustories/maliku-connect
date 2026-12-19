package com.minicoy.connect.data

import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException

/** Thrown when the user must confirm their email before logging in. */
class EmailNotConfirmedException : Exception("Email not confirmed")

/** Sign-up for an email that already has a confirmed account (Supabase hides this on purpose). */
class AccountExistsException : Exception("Account exists")

/** Turns any backend/network error into a short, friendly sentence for the screen. */
class GoogleCancelledException : Exception("Sign-in cancelled")
class GoogleNoAccountException : Exception("No Google account")
class GoogleNotReadyException : Exception("Google sign-in not configured")

fun Throwable.toUserMessage(): String = when (this) {
    is GoogleCancelledException -> "Google sign-in was cancelled."
    is GoogleNoAccountException -> "No Google account found on this phone. Add one in your phone's Settings → Accounts, or use email instead."
    is GoogleNotReadyException -> "Google sign-in isn't switched on yet. Please use email for now."
    is HttpRequestException, is HttpRequestTimeoutException, is IOException ->
        "No connection to the island server. Check your internet and try again."
    is WrongPasswordException -> "Your current password is incorrect."
    is AccountExistsException ->
        "An account with this email already exists. Log in, or use Forgot password."
    is AuthWeakPasswordException ->
        "Choose a stronger password: at least 8 characters, mixing letters and numbers."
    is AuthRestException -> when (errorCode) {
        AuthErrorCode.InvalidCredentials -> "Email or password is incorrect."
        AuthErrorCode.EmailNotConfirmed -> "Please confirm your email first. Check your inbox."
        AuthErrorCode.UserAlreadyExists -> "An account with this email already exists. Try logging in."
        AuthErrorCode.WeakPassword -> "Choose a stronger password: at least 8 characters."
        AuthErrorCode.OverEmailSendRateLimit -> "Too many emails sent. Please wait a few minutes and try again."
        AuthErrorCode.EmailAddressInvalid -> "That email address doesn't look right."
        AuthErrorCode.SamePassword -> "Your new password must be different from the old one."
        AuthErrorCode.OtpExpired -> "That code is wrong or has expired. Check it, or tap Resend for a new one."
        AuthErrorCode.OverRequestRateLimit -> "Too many attempts. Please wait a few minutes and try again."
        AuthErrorCode.SignupDisabled -> "New sign-ups are paused right now. Please try again later."
        else -> errorDescription.ifBlank { "Something went wrong. Please try again." }
    }
    is PostgrestRestException -> when (code) {
        // Row-level security said no: usually a suspended account, or someone else's content.
        "42501" -> "You can't do that. If your account was suspended, please contact a moderator."
        // Our own database functions raise friendly sentences ("Chat not available", …).
        "P0001" -> error.ifBlank { "Something went wrong. Please try again." }
        "23514", "22001" -> "Some of the details are too long or not allowed."
        "23505" -> if (message?.contains("username") == true) "That username is taken." else "That already exists."
        else -> "Something went wrong. Please try again."
    }
    else -> "Something went wrong. Please try again."
}
