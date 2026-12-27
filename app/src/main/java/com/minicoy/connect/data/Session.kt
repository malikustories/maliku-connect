package com.minicoy.connect.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import java.io.IOException

/** I'm signed in, but the login can't be renewed until there's signal again. Told to people as "no connection". */
class SessionNotReadyException : IOException("Login not renewed yet")

/** Whose saved screens are on show while the login can't be renewed. Set by AppViewModel. */
object SavedUser { @Volatile var id: String? = null }

/**
 * The database as me. While my login isn't renewed the server would answer as if to a stranger: with
 * empty lists, which would then replace the saved copies. So until then this fails like having no signal.
 */
internal val SupabaseClient.signedInDb: Postgrest
    get() = when (auth.sessionStatus.value) {
        is SessionStatus.Initializing, is SessionStatus.RefreshFailure -> throw SessionNotReadyException()
        else -> postgrest
    }

internal val SupabaseClient.myUserId: String
    get() = auth.currentUserOrNull()?.id ?: SavedUser.id ?: error("Not signed in")
