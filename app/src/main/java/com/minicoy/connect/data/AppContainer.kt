package com.minicoy.connect.data

import android.content.Context
import com.minicoy.connect.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.Storage

/**
 * Simple manual dependency container. Repositories get added here milestone by milestone.
 */
class AppContainer(val appContext: Context) {

    val isBackendConfigured: Boolean =
        BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_KEY.isNotBlank()

    /** Whether the app is in front, which is when live links to the server are held. */
    val front = AppFront()

    val supabase: SupabaseClient by lazy {
        check(isBackendConfigured) { "Supabase URL/key missing from local.properties" }
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_KEY,
        ) {
            install(Auth) {
                flowType = FlowType.PKCE
                scheme = AuthRepository.SCHEME
                host = AuthRepository.HOST
            }
            install(Postgrest)
            install(Storage)
            install(Realtime) { disconnectOnEmptyChannelsAfter = AppFront.EMPTY_AFTER }
        }.also { front.closeWhenAway(it.realtime) }
    }

    val authRepository by lazy { AuthRepository(supabase) }
    val profileRepository by lazy { ProfileRepository(supabase) }
    val feedRepository by lazy { FeedRepository(supabase, front) }
    val announcementRepository by lazy { AnnouncementRepository(supabase) }
    val directoryRepository by lazy { DirectoryRepository(supabase) }
    val marketRepository by lazy { MarketRepository(supabase, front) }
    val businessNames by lazy { BusinessNames(marketRepository, offlineCache) }
    val islandRepository by lazy { IslandRepository(supabase) }
    val classifiedsRepository by lazy { ClassifiedsRepository(supabase) }
    val prayerSettings by lazy { PrayerSettingsStore(appContext) }
    val chatRepository by lazy { ChatRepository(supabase, front) }
    val presence by lazy { PresenceHub(supabase, chatRepository) }
    val moderationRepository by lazy { ModerationRepository(supabase) }
    val offlineCache by lazy { OfflineCache(appContext) }
    val postDrafts by lazy { PostDrafts(appContext) }
    val weatherRepository by lazy { WeatherRepository(offlineCache) }
    val appearance by lazy { AppearanceStore(appContext) }
    val push by lazy { PushManager(appContext, supabase) }
    val appConfig by lazy { AppConfigStore(appContext, supabase) }
}
