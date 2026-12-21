package com.minicoy.connect.admin

import android.app.Application
import com.minicoy.connect.admin.data.AdminRepository
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest

class AdminApp : Application() {
    val repo: AdminRepository by lazy {
        AdminRepository(
            createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY) {
                install(Auth)
                install(Postgrest)
            }
        )
    }
}
