package com.dualcity.btcwidget.model

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class WidgetTheme {
    LIGHT,
    DARK
}

enum class TemperatureUnit {
    CELSIUS,
    FAHRENHEIT
}

enum class BtcRefreshInterval(val minutes: Long, val label: String) {
    MIN_1(1L, "1m"),
    MIN_3(3L, "3m"),
    MIN_5(5L, "5m"),
    MIN_15(15L, "15m"),
    MIN_30(30L, "30m"),
    HOUR_1(60L, "1h"),
    HOUR_3(180L, "3h"),
    HOUR_6(360L, "6h");

    val isSubPeriodic: Boolean
        get() = minutes < 15L

    companion object {
        val DEFAULT = MIN_30

        fun fromMinutes(minutes: Long): BtcRefreshInterval =
            entries.firstOrNull { it.minutes == minutes } ?: DEFAULT
    }
}

enum class LocationRefreshInterval(val minutes: Long, val label: String) {
    MIN_5(5L, "5m"),
    MIN_15(15L, "15m"),
    MIN_45(45L, "45m"),
    HOUR_1(60L, "1h"),
    HOUR_3(180L, "3h");

    val isSubPeriodic: Boolean
        get() = minutes < 15L

    companion object {
        val DEFAULT = MIN_45

        fun fromMinutes(minutes: Long): LocationRefreshInterval =
            entries.firstOrNull { it.minutes == minutes } ?: DEFAULT
    }
}

data class CityOption(
    val name: String,
    val country: String,
    val region: String? = null,
    val latitude: Double,
    val longitude: Double,
    val timezoneId: String
) {
    val displaySubtitle: String
        get() = listOfNotNull(region?.takeIf { it.isNotBlank() && it != name }, country.takeIf { it.isNotBlank() })
            .joinToString(", ")

    companion object {
        val DEFAULT = CityOption(
            name = "New York",
            country = "United States",
            region = "New York",
            latitude = 40.7128,
            longitude = -74.0060,
            timezoneId = "America/New_York"
        )
    }
}

data class WeatherSnapshot(
    val temperatureC: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val timezoneId: String
)

data class BtcQuote(
    val priceUsd: Double,
    val previousCloseUsd: Double,
    val changePercent: Double,
    val sparklinePoints: List<Double>,
    val updatedAtEpochMs: Long
)

object WidgetFontSizes {
    const val TIME_MIN_SP = 14
    const val TIME_MAX_SP = 64
    const val TIME_DEFAULT_SP = 22

    const val PLACE_MIN_SP = 8
    const val PLACE_MAX_SP = 36
    const val PLACE_DEFAULT_SP = 11

    const val DATE_MIN_SP = 8
    const val DATE_MAX_SP = 36
    const val DATE_DEFAULT_SP = 11

    const val WEATHER_MIN_SP = 8
    const val WEATHER_MAX_SP = 36
    const val WEATHER_DEFAULT_SP = 12

    const val BTC_MIN_SP = 8
    const val BTC_MAX_SP = 36
    const val BTC_DEFAULT_SP = 14

    fun clampTime(sp: Int): Int = sp.coerceIn(TIME_MIN_SP, TIME_MAX_SP)
    fun clampPlace(sp: Int): Int = sp.coerceIn(PLACE_MIN_SP, PLACE_MAX_SP)
    fun clampDate(sp: Int): Int = sp.coerceIn(DATE_MIN_SP, DATE_MAX_SP)
    fun clampWeather(sp: Int): Int = sp.coerceIn(WEATHER_MIN_SP, WEATHER_MAX_SP)
    fun clampBtc(sp: Int): Int = sp.coerceIn(BTC_MIN_SP, BTC_MAX_SP)
}

data class WidgetConfig(
    val secondCity: CityOption,
    val theme: WidgetTheme = WidgetTheme.LIGHT,
    val tempUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val timeFontSizeSp: Int = WidgetFontSizes.TIME_DEFAULT_SP,
    val placeFontSizeSp: Int = WidgetFontSizes.PLACE_DEFAULT_SP,
    val dateFontSizeSp: Int = WidgetFontSizes.DATE_DEFAULT_SP,
    val weatherFontSizeSp: Int = WidgetFontSizes.WEATHER_DEFAULT_SP,
    val btcFontSizeSp: Int = WidgetFontSizes.BTC_DEFAULT_SP,
    val btcRefreshInterval: BtcRefreshInterval = BtcRefreshInterval.DEFAULT,
    val locationRefreshInterval: LocationRefreshInterval = LocationRefreshInterval.DEFAULT
)

data class WidgetState(
    val currentCityName: String,
    val currentLat: Double?,
    val currentLon: Double?,
    val currentWeather: WeatherSnapshot?,
    val secondCity: CityOption,
    val secondWeather: WeatherSnapshot?,
    val btcQuote: BtcQuote?,
    val lastUpdatedEpochMs: Long,
    val locationPermissionMissing: Boolean = false
)

object WidgetFormatters {

    fun celsiusToFahrenheit(tempC: Double): Double = (tempC * 9.0 / 5.0) + 32.0

    fun formatTemperature(tempC: Double, unit: TemperatureUnit): String {
        val value = when (unit) {
            TemperatureUnit.CELSIUS -> tempC
            TemperatureUnit.FAHRENHEIT -> celsiusToFahrenheit(tempC)
        }
        return "${value.roundToInt()}°"
    }

    fun formatBtcPrice(priceUsd: Double): String {
        if (!priceUsd.isFinite() || priceUsd < 0.0) return "$--"
        return if (priceUsd >= 1000.0) {
            val nf = NumberFormat.getIntegerInstance(Locale.US)
            "$${nf.format(priceUsd.roundToInt())}"
        } else {
            val nf = NumberFormat.getNumberInstance(Locale.US).apply {
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }
            "$${nf.format(priceUsd)}"
        }
    }

    fun formatPercentChange(changePercent: Double): String {
        if (!changePercent.isFinite()) return "--%"
        val sign = when {
            changePercent > 0.004 -> "+"
            changePercent < -0.004 -> "-"
            else -> ""
        }
        return String.format(Locale.US, "%s%.2f%%", sign, abs(changePercent))
    }

    fun weatherDescription(weatherCode: Int): String = when (weatherCode) {
        0 -> "Clear"
        1, 2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
        71, 73, 75, 77, 85, 86 -> "Snow"
        95, 96, 99 -> "Thunderstorm"
        else -> "Weather"
    }
}
