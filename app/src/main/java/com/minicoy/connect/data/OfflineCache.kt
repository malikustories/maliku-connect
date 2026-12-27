package com.minicoy.connect.data

import android.content.Context
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Last good copy of each main screen, kept in the app's private cache on the phone.
 * Screens show it straight away and replace it once the network answers, so the app is
 * useful with no signal (at sea, during outages). Cleared when the user logs out.
 */
class OfflineCache(context: Context) {
    @PublishedApi internal val dir = File(context.cacheDir, "offline")
    @PublishedApi internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    inline fun <reified T> read(key: String): T? =
        runCatching { json.decodeFromString<T>(File(dir, "$key.json").readText()) }.getOrNull()

    inline fun <reified T> write(key: String, value: T) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "$key.json.tmp")
            tmp.writeText(json.encodeToString(value))
            val file = File(dir, "$key.json")
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }

    fun remove(key: String) { runCatching { File(dir, "$key.json").delete() } }

    fun clear() {
        runCatching { dir.deleteRecursively() }
    }
}
