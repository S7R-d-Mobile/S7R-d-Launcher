package com.s7rd.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WeatherNow(val tempC: Int, val code: Int, val isDay: Boolean, val hiC: Int, val loC: Int, val at: Long) {
    val emoji get() = when (code) {
        0 -> if (isDay) "☀️" else "🌙"; 1, 2 -> if (isDay) "🌤" else "☁️"; 3 -> "☁️"; 45, 48 -> "🌫"
        in 51..67, in 80..82 -> "🌧"; in 71..77, 85, 86 -> "❄️"; in 95..99 -> "⛈"; else -> "🌡"
    }
    val label get() = when (code) {
        0 -> "Clear"; 1 -> "Mostly clear"; 2 -> "Partly cloudy"; 3 -> "Cloudy"; 45, 48 -> "Fog"
        in 51..57 -> "Drizzle"; in 61..67 -> "Rain"; in 71..77 -> "Snow"; in 80..82 -> "Showers"; 85, 86 -> "Snow showers"
        in 95..99 -> "Thunderstorm"; else -> ""
    }
}

/** Weather from Open-Meteo (free, no account). Uses the phone's approximate location, rounded. */
object Weather {
    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun cached(ctx: Context): WeatherNow? = ctx.getSharedPreferences("weather", Context.MODE_PRIVATE).getString("now", null)?.let {
        runCatching { JSONObject(it).let { j -> WeatherNow(j.getInt("t"), j.getInt("c"), j.getBoolean("d"), j.getInt("hi"), j.getInt("lo"), j.getLong("at")) } }.getOrNull()
    }

    @Suppress("MissingPermission")
    suspend fun now(ctx: Context): WeatherNow? = withContext(Dispatchers.IO) {
        val c = cached(ctx)
        if (c != null && System.currentTimeMillis() - c.at < 30 * 60_000) return@withContext c
        if (!hasPermission(ctx)) return@withContext c
        val lm = ctx.getSystemService(LocationManager::class.java)
        val loc = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time } ?: return@withContext c
        runCatching {
            val lat = "%.2f".format(java.util.Locale.US, loc.latitude); val lon = "%.2f".format(java.util.Locale.US, loc.longitude)
            val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto")
            val conn = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 5000; readTimeout = 5000 }
            val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val cur = j.getJSONObject("current"); val d = j.getJSONObject("daily")
            WeatherNow(
                cur.getDouble("temperature_2m").toInt(), cur.getInt("weather_code"), cur.getInt("is_day") == 1,
                d.getJSONArray("temperature_2m_max").getDouble(0).toInt(), d.getJSONArray("temperature_2m_min").getDouble(0).toInt(),
                System.currentTimeMillis(),
            ).also { w ->
                ctx.getSharedPreferences("weather", Context.MODE_PRIVATE).edit().putString("now",
                    JSONObject().put("t", w.tempC).put("c", w.code).put("d", w.isDay).put("hi", w.hiC).put("lo", w.loC).put("at", w.at).toString()).apply()
            }
        }.getOrNull() ?: c
    }
}
