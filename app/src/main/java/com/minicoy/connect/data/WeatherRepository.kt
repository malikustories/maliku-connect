package com.minicoy.connect.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class WeatherHour(val time: String, val code: Int, val isDay: Boolean, val temp: Double)

/** One reading of Minicoy's weather and sea, as shown on the weather card. */
@Serializable
data class WeatherSnapshot(
    val time: String,
    val temp: Double,
    val feels: Double,
    val humidity: Int,
    val windKmh: Double,
    val windDir: Int,
    val code: Int,
    val isDay: Boolean,
    val hi: Double,
    val lo: Double,
    val sunrise: String,
    val sunset: String,
    val uvMax: Double,
    val waveM: Double? = null,
    val wavePeriod: Double? = null,
    val seaTemp: Double? = null,
    val hours: List<WeatherHour> = emptyList(),
    val fetchedAt: Long = 0,
)

/**
 * Live weather for Minicoy from Open-Meteo (free, no account or key; data CC BY 4.0).
 * Air from the forecast API, waves and sea temperature from the marine API. The last reading is
 * kept on the phone so the card shows something offline.
 */
class WeatherRepository(private val cache: OfflineCache) {
    private val _snapshot = MutableStateFlow(cache.read<WeatherSnapshot>(KEY))
    val snapshot: StateFlow<WeatherSnapshot?> = _snapshot.asStateFlow()
    private val mutex = Mutex()

    private val isStale get() = System.currentTimeMillis() - (_snapshot.value?.fetchedAt ?: 0L) > FRESH_MS

    suspend fun refresh(force: Boolean = false) = mutex.withLock {
        if (!force && !isStale) return@withLock
        val s = withContext(Dispatchers.IO) { fetch() }
        _snapshot.value = s
        cache.write(KEY, s)
    }

    private fun getJson(url: String): JsonObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode !in 200..299) throw IOException("Weather service returned ${c.responseCode}")
            return Json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }).jsonObject
        } finally {
            c.disconnect()
        }
    }

    private fun fetch(): WeatherSnapshot {
        val f = getJson(FORECAST_URL)
        val sea = runCatching { getJson(MARINE_URL).obj("current") }.getOrNull()
        val cur = f.obj("current")
        val daily = f.obj("daily")
        val hourly = f.obj("hourly")
        val times = hourly.arr("time").map { it.jsonPrimitive.content }
        val temps = hourly.arr("temperature_2m").map { it.jsonPrimitive.doubleOrNull ?: 0.0 }
        val codes = hourly.arr("weather_code").map { it.jsonPrimitive.intOrNull ?: 3 }
        val days = hourly.arr("is_day").map { it.jsonPrimitive.intOrNull == 1 }
        val hours = times.indices.take(5).map { WeatherHour(times[it], codes[it], days[it], temps[it]) }
        return WeatherSnapshot(
            time = cur["time"]?.jsonPrimitive?.content ?: "",
            temp = cur.d("temperature_2m"),
            feels = cur.d("apparent_temperature"),
            humidity = cur.d("relative_humidity_2m").toInt(),
            windKmh = cur.d("wind_speed_10m"),
            windDir = cur.d("wind_direction_10m").toInt(),
            code = cur.d("weather_code").toInt(),
            isDay = cur.d("is_day") == 1.0,
            hi = daily.first("temperature_2m_max"),
            lo = daily.first("temperature_2m_min"),
            sunrise = daily.arr("sunrise").firstOrNull()?.jsonPrimitive?.content ?: "",
            sunset = daily.arr("sunset").firstOrNull()?.jsonPrimitive?.content ?: "",
            uvMax = daily.first("uv_index_max"),
            waveM = sea?.dn("wave_height"),
            wavePeriod = sea?.dn("wave_period"),
            seaTemp = sea?.dn("sea_surface_temperature"),
            hours = hours,
            fetchedAt = System.currentTimeMillis(),
        )
    }

    private fun JsonObject.obj(k: String) = this[k]?.jsonObject ?: throw IOException("Weather data is missing $k")
    private fun JsonObject.arr(k: String) = this[k]?.jsonArray ?: JsonArray(emptyList())
    private fun JsonObject.dn(k: String) = this[k]?.jsonPrimitive?.doubleOrNull
    private fun JsonObject.d(k: String) = dn(k) ?: 0.0
    private fun JsonObject.first(k: String) = arr(k).firstOrNull()?.jsonPrimitive?.doubleOrNull ?: 0.0

    companion object {
        private const val KEY = "weather"
        private const val FRESH_MS = 10 * 60_000L
        // Minicoy (Maliku), Lakshadweep
        private const val LAT = "8.2833"
        private const val LON = "73.05"
        private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast?latitude=$LAT&longitude=$LON" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m,wind_direction_10m" +
            "&hourly=temperature_2m,weather_code,is_day" +
            "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max" +
            "&timezone=Asia%2FKolkata&forecast_hours=6&forecast_days=1"
        private const val MARINE_URL = "https://marine-api.open-meteo.com/v1/marine?latitude=$LAT&longitude=$LON" +
            "&current=wave_height,wave_period,sea_surface_temperature&timezone=Asia%2FKolkata"
    }
}
