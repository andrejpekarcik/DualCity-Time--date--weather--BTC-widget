package com.dualcity.btcwidget.data

import com.dualcity.btcwidget.model.CityOption
import com.dualcity.btcwidget.model.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

object OpenMeteoClient {

    private const val FORECAST_BASE = "https://api.open-meteo.com/v1/forecast"
    private const val GEOCODING_BASE = "https://geocoding-api.open-meteo.com/v1/search"

    suspend fun fetchCurrentWeather(latitude: Double, longitude: Double): Result<WeatherSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val latStr = String.format(Locale.US, "%.4f", latitude)
                val lonStr = String.format(Locale.US, "%.4f", longitude)
                val url =
                    "$FORECAST_BASE?latitude=$latStr&longitude=$lonStr&current=temperature_2m,weather_code,is_day&timezone=auto"
                val body = httpGet(url)
                parseForecastResponse(body)
            }
        }

    suspend fun searchCities(query: String, limit: Int = 10): Result<List<CityOption>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                if (trimmed.length < 2) return@runCatching emptyList()
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val url = "$GEOCODING_BASE?name=$encoded&count=$limit&language=en&format=json"
                val body = httpGet(url)
                parseGeocodingResponse(body)
            }
        }

    fun parseForecastResponse(jsonBody: String): WeatherSnapshot {
        val root = JsonParser.parseObject(jsonBody)
        val current = root.obj("current")
            ?: throw IllegalArgumentException("Missing 'current' block in Open-Meteo response")
        val tempC = current.dbl("temperature_2m")
            ?: throw IllegalArgumentException("Missing 'temperature_2m' in Open-Meteo response")
        val weatherCode = current.intVal("weather_code") ?: -1
        val isDay = (current.intVal("is_day") ?: 1) == 1
        val timezone = root.str("timezone").orEmpty().ifBlank { "UTC" }

        return WeatherSnapshot(
            temperatureC = tempC,
            weatherCode = weatherCode,
            isDay = isDay,
            timezoneId = timezone
        )
    }

    fun parseGeocodingResponse(jsonBody: String): List<CityOption> {
        val root = JsonParser.parseObject(jsonBody)
        val results = root.arr("results") ?: return emptyList()
        return results.mapNotNull { entry ->
            @Suppress("UNCHECKED_CAST")
            val obj = entry as? Map<String, Any?> ?: return@mapNotNull null
            val name = obj.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val lat = obj.dbl("latitude") ?: return@mapNotNull null
            val lon = obj.dbl("longitude") ?: return@mapNotNull null
            val country = obj.str("country").orEmpty()
            val region = obj.str("admin1")
            val timezone = obj.str("timezone")?.takeIf { it.isNotBlank() } ?: "UTC"
            CityOption(
                name = name,
                country = country,
                region = region,
                latitude = lat,
                longitude = lon,
                timezoneId = timezone
            )
        }
    }

    private fun httpGet(urlString: String): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Open-Meteo HTTP $code")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
