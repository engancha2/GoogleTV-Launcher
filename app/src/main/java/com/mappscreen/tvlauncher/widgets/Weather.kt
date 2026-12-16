package com.mappscreen.tvlauncher.widgets

import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.util.Http
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Weather from Open-Meteo (open-meteo.com): no API key, free for non-commercial use.
 * Blocking calls: run them on a background thread.
 */
object Weather {
    class Place(val name: String, val detail: String, val lat: Double, val lon: Double)
    class Day(val date: java.util.Date?, val code: Int, val max: Double, val min: Double)
    class Report(val temp: Double, val code: Int, val isDay: Boolean, val days: List<Day>)

    private const val MAX_BYTES = 512L * 1024

    fun search(name: String, language: String): List<Place> {
        val q = URLEncoder.encode(name.trim(), "UTF-8")
        val json = String(Http.get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=6&language=$language&format=json", MAX_BYTES))
        val arr = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val detail = listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.joinToString(", ")
            Place(o.optString("name"), detail, o.optDouble("latitude"), o.optDouble("longitude"))
        }
    }

    /** Raw JSON, kept as the cache. */
    fun fetch(lat: Double, lon: Double, fahrenheit: Boolean): String {
        val unit = if (fahrenheit) "&temperature_unit=fahrenheit" else ""
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,weather_code,is_day" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=4%s",
            lat, lon, unit,
        )
        return String(Http.get(url, MAX_BYTES))
    }

    fun parse(json: String): Report? = try {
        val root = JSONObject(json)
        val cur = root.getJSONObject("current")
        val daily = root.getJSONObject("daily")
        val time = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val max = daily.getJSONArray("temperature_2m_max")
        val min = daily.getJSONArray("temperature_2m_min")
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val days = (0 until time.length()).map { i ->
            Day(runCatching { fmt.parse(time.getString(i)) }.getOrNull(), codes.optInt(i), max.optDouble(i), min.optDouble(i))
        }
        Report(cur.getDouble("temperature_2m"), cur.optInt("weather_code"), cur.optInt("is_day", 1) == 1, days)
    } catch (e: Exception) {
        null
    }

    /** WMO weather code → emoji. */
    fun icon(code: Int, isDay: Boolean = true): String = when (code) {
        0 -> if (isDay) "☀️" else "🌙"
        1 -> if (isDay) "🌤️" else "🌙"
        2 -> "⛅"
        3 -> "☁️"
        45, 48 -> "🌫️"
        in 51..57 -> "🌦️"
        in 61..67, in 80..82 -> "🌧️"
        in 71..77, 85, 86 -> "🌨️"
        in 95..99 -> "⛈️"
        else -> "🌡️"
    }

    fun describe(code: Int): Int = when (code) {
        0 -> R.string.weather_clear
        1, 2 -> R.string.weather_partly
        3 -> R.string.weather_cloudy
        45, 48 -> R.string.weather_fog
        in 51..57 -> R.string.weather_drizzle
        in 61..67, in 80..82 -> R.string.weather_rain
        in 71..77, 85, 86 -> R.string.weather_snow
        in 95..99 -> R.string.weather_storm
        else -> R.string.weather_unknown
    }
}
