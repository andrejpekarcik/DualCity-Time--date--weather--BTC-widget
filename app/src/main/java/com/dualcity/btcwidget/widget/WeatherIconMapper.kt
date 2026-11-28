package com.dualcity.btcwidget.widget

import androidx.annotation.DrawableRes
import com.dualcity.btcwidget.R

object WeatherIconMapper {

    enum class WeatherKind {
        CLEAR_DAY,
        CLEAR_NIGHT,
        PARTLY_CLOUDY_DAY,
        PARTLY_CLOUDY_NIGHT,
        CLOUDY,
        FOG,
        DRIZZLE,
        RAIN,
        SNOW,
        THUNDERSTORM,
        UNKNOWN
    }

    fun classify(weatherCode: Int, isDay: Boolean): WeatherKind = when (weatherCode) {
        0 -> if (isDay) WeatherKind.CLEAR_DAY else WeatherKind.CLEAR_NIGHT
        1, 2 -> if (isDay) WeatherKind.PARTLY_CLOUDY_DAY else WeatherKind.PARTLY_CLOUDY_NIGHT
        3 -> WeatherKind.CLOUDY
        45, 48 -> WeatherKind.FOG
        51, 53, 55, 56, 57 -> WeatherKind.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> WeatherKind.RAIN
        71, 73, 75, 77, 85, 86 -> WeatherKind.SNOW
        95, 96, 99 -> WeatherKind.THUNDERSTORM
        else -> WeatherKind.UNKNOWN
    }

    @DrawableRes
    fun iconRes(weatherCode: Int?, isDay: Boolean): Int {
        val code = weatherCode ?: return R.drawable.ic_weather_unknown
        return when (classify(code, isDay)) {
            WeatherKind.CLEAR_DAY -> R.drawable.ic_weather_sun
            WeatherKind.CLEAR_NIGHT -> R.drawable.ic_weather_moon
            WeatherKind.PARTLY_CLOUDY_DAY -> R.drawable.ic_weather_partly_cloudy_day
            WeatherKind.PARTLY_CLOUDY_NIGHT -> R.drawable.ic_weather_partly_cloudy_night
            WeatherKind.CLOUDY -> R.drawable.ic_weather_cloudy
            WeatherKind.FOG -> R.drawable.ic_weather_fog
            WeatherKind.DRIZZLE -> R.drawable.ic_weather_drizzle
            WeatherKind.RAIN -> R.drawable.ic_weather_rain
            WeatherKind.SNOW -> R.drawable.ic_weather_snow
            WeatherKind.THUNDERSTORM -> R.drawable.ic_weather_thunderstorm
            WeatherKind.UNKNOWN -> R.drawable.ic_weather_unknown
        }
    }
}
