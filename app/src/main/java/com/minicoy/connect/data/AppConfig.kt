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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put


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
    val design: kotlinx.serialization.json.JsonElement? = null,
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

    /** How the app looks, set on the server and kept on this phone so it also holds with no signal. */
    private val _design = MutableStateFlow(readDesign(prefs.getString("design", null)))
    val design: StateFlow<AppDesign> = _design.asStateFlow()

    init { com.minicoy.connect.ui.theme.VillageThemes.use(_design.value.villages) }

    private fun readDesign(text: String?): AppDesign = runCatching {
        AppDesign.read(kotlinx.serialization.json.Json.parseToJsonElement(text ?: "{}") as JsonObject)
    }.getOrDefault(AppDesign())

    private fun useDesign(json: kotlinx.serialization.json.JsonElement?) {
        val text = (json ?: return).toString()
        prefs.edit().putString("design", text).apply()
        _design.value = readDesign(text)
        com.minicoy.connect.ui.theme.VillageThemes.use(_design.value.villages)
    }

    private val _dismissed = MutableStateFlow(prefs.getInt("dismissed_version", 0))
    /** The newest version the user tapped "Later" on, so the notice doesn't nag every launch. */
    val dismissedVersion: StateFlow<Int> = _dismissed.asStateFlow()

    /**
     * Anonymous install count: a random id made once per install (no account, name or phone
     * number attached), sent with the app version. Lets the owner see installs and active phones.
     */
    private val installId: String = prefs.getString("install_id", null)
        ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString("install_id", it).apply() }

    private suspend fun ping() {
        runCatching {
            supabase.postgrest.rpc("ping_install", buildJsonObject {
                put("install", installId)
                put("version_code", BuildConfig.VERSION_CODE)
                put("version_name", BuildConfig.VERSION_NAME)
                put("sdk", android.os.Build.VERSION.SDK_INT)
            })
        }
    }

    /** Fetch the latest settings; on failure keep what we had (the app still works offline). */
    suspend fun refresh() {
        ping()
        runCatching {
            supabase.postgrest.from("app_config").select { filter { eq("id", 1) } }.decodeSingle<AppConfig>()
        }.onSuccess { _config.value = it; useDesign(it.design) }
    }

    fun dismiss(versionCode: Int) {
        prefs.edit().putInt("dismissed_version", versionCode).apply()
        _dismissed.value = versionCode
    }
}
