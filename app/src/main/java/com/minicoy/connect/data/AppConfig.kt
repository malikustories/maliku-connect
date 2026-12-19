package com.minicoy.connect.data

import android.content.Context
import com.minicoy.connect.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Remote settings from public.app_config: change these on the server, every phone follows. */
@Serializable
data class AppConfig(
    @SerialName("latest_version_code") val latestVersionCode: Int = 0,
    @SerialName("latest_version_name") val latestVersionName: String = "",
    @SerialName("min_version_code") val minVersionCode: Int = 0,
    @SerialName("apk_url") val apkUrl: String = "",
    @SerialName("release_notes") val releaseNotes: String? = null,
    @SerialName("banner_text") val bannerText: String? = null,
    @SerialName("banner_link") val bannerLink: String? = null,
    @SerialName("maintenance_message") val maintenanceMessage: String? = null,
    val features: JsonObject = JsonObject(emptyMap()),
) {
    val mustUpdate: Boolean get() = BuildConfig.VERSION_CODE < minVersionCode
    val updateAvailable: Boolean get() = BuildConfig.VERSION_CODE < latestVersionCode && apkUrl.isNotBlank()

    /** A feature is on unless the server explicitly turns it off (missing = on). */
    fun featureOn(key: String): Boolean = features[key]?.jsonPrimitive?.booleanOrNull ?: true
}

class AppConfigStore(context: Context, private val supabase: SupabaseClient) {
    private val prefs = context.getSharedPreferences("app_config", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(AppConfig())
    val config: StateFlow<AppConfig> = _config.asStateFlow()

    private val _dismissed = MutableStateFlow(prefs.getInt("dismissed_version", 0))
    /** The newest version the user tapped "Later" on, so the notice doesn't nag every launch. */
    val dismissedVersion: StateFlow<Int> = _dismissed.asStateFlow()

    /** Fetch the latest settings; on failure keep what we had (the app still works offline). */
    suspend fun refresh() {
        runCatching {
            supabase.postgrest.from("app_config").select { filter { eq("id", 1) } }.decodeSingle<AppConfig>()
        }.onSuccess { _config.value = it }
    }

    fun dismiss(versionCode: Int) {
        prefs.edit().putInt("dismissed_version", versionCode).apply()
        _dismissed.value = versionCode
    }
}
