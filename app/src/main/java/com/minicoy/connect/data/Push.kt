package com.minicoy.connect.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.minicoy.connect.BuildConfig
import com.minicoy.connect.MainActivity
import com.minicoy.connect.MinicoyApp
import com.minicoy.connect.R
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.coroutines.resume

/**
 * Push notifications (Firebase Cloud Messaging). The server decides who hears about what;
 * this phone registers its token with its own on/off choices and turns incoming data messages
 * into notifications in the right channel.
 */
class PushManager(private val context: Context, private val supabase: SupabaseClient) {
    data class Prefs(val messages: Boolean = true, val orders: Boolean = true, val birthdays: Boolean = true, val ships: Boolean = false)

    private val store = context.getSharedPreferences("push", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _prefs = MutableStateFlow(
        Prefs(store.getBoolean("messages", true), store.getBoolean("orders", true), store.getBoolean("birthdays", true), store.getBoolean("ships", false))
    )
    val prefs: StateFlow<Prefs> = _prefs.asStateFlow()

    /** Starts Firebase from the build-time settings (no Google build plugin needed). */
    fun init() {
        if (BuildConfig.FIREBASE_APP_ID.isBlank() || FirebaseApp.getApps(context).isNotEmpty()) return
        FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder()
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                .build(),
        )
        createChannels(context)
    }

    private val ready get() = FirebaseApp.getApps(context).isNotEmpty()

    private suspend fun token(): String? = if (!ready) null else suspendCancellableCoroutine { c ->
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { c.resume(it) }
            .addOnFailureListener { c.resume(null) }
    }

    /** Call when signed in, and whenever Firebase gives this phone a new token. */
    fun register(newToken: String? = null) {
        if (supabase.auth.currentUserOrNull() == null) return
        scope.launch {
            val t = newToken ?: token() ?: return@launch
            val p = _prefs.value
            runCatching {
                supabase.postgrest.rpc("register_push_device", buildJsonObject {
                    put("device_token", t); put("want_messages", p.messages); put("want_orders", p.orders)
                    put("want_birthdays", p.birthdays); put("want_ships", p.ships)
                })
            }
        }
    }

    /** Before signing out: this phone stops receiving that account's notifications. */
    suspend fun unregister() {
        val t = token() ?: return
        runCatching { supabase.postgrest.rpc("unregister_push_device", buildJsonObject { put("device_token", t) }) }
    }

    fun update(p: Prefs) {
        store.edit().putBoolean("messages", p.messages).putBoolean("orders", p.orders)
            .putBoolean("birthdays", p.birthdays).putBoolean("ships", p.ships).apply()
        _prefs.value = p
        register()
    }

    companion object {
        val CHANNELS = listOf(
            Triple("messages", "Messages", "New chat messages"),
            Triple("orders", "Orders", "New orders and order updates"),
            Triple("ships", "Ship updates", "LakShip posts about Minicoy (unofficial)"),
            Triple("birthdays", "Birthdays", "Birthday wishes"),
            Triple("updates", "Updates", "Your business reviews and announcements from the Minicoy Connect team"),
        )

        fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            CHANNELS.forEach { (id, name, desc) ->
                if (nm.getNotificationChannel(id) == null) {
                    val importance = if (id == "ships" || id == "birthdays") NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_HIGH
                    nm.createNotificationChannel(NotificationChannel(id, name, importance).apply { description = desc })
                }
            }
        }

        fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
}

/** Receives Firebase messages: new tokens and data messages from push-send. */
class MinicoyMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        (application as MinicoyApp).container.push.register(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val d = message.data
        val title = d["title"] ?: return
        val body = d["body"].orEmpty()
        val channel = d["channel"]?.takeIf { c -> PushManager.CHANNELS.any { it.first == c } } ?: "messages"
        val tag = d["tag"] ?: title
        PushManager.createChannels(this)
        if (!PushManager.canNotify(this)) return
        val open = PendingIntent.getActivity(
            this, tag.hashCode(),
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_ROUTE, d["route"]).putExtra(EXTRA_ID, d["id"]),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .setPriority(if (channel == "messages" || channel == "orders") NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (channel == "messages") NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_STATUS)
            .build()
        try { NotificationManagerCompat.from(this).notify(tag, 0, n) } catch (_: SecurityException) { }
    }

    companion object {
        const val EXTRA_ROUTE = "push_route"
        const val EXTRA_ID = "push_id"
    }
}
