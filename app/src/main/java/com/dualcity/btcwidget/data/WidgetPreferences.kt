package com.dualcity.btcwidget.data

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.SharedPreferences
import com.dualcity.btcwidget.model.BtcQuote
import com.dualcity.btcwidget.model.BtcRefreshInterval
import com.dualcity.btcwidget.model.CityOption
import com.dualcity.btcwidget.model.LocationRefreshInterval
import com.dualcity.btcwidget.model.TemperatureUnit
import com.dualcity.btcwidget.model.WeatherSnapshot
import com.dualcity.btcwidget.model.WidgetConfig
import com.dualcity.btcwidget.model.WidgetFontSizes
import com.dualcity.btcwidget.model.WidgetState
import com.dualcity.btcwidget.model.WidgetTheme
import java.util.Locale

class WidgetPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getConfig(appWidgetId: Int = DEFAULT_WIDGET_ID): WidgetConfig {
        val prefix = configPrefix(appWidgetId)
        val hasCustom = prefs.contains("${prefix}city_name")
        val effectivePrefix = if (hasCustom) prefix else configPrefix(DEFAULT_WIDGET_ID)

        val cityName = prefs.getString("${effectivePrefix}city_name", null)
        val secondCity = if (cityName != null) {
            CityOption(
                name = cityName,
                country = prefs.getString("${effectivePrefix}city_country", "").orEmpty(),
                region = prefs.getString("${effectivePrefix}city_region", null),
                latitude = prefs.getFloat("${effectivePrefix}city_lat", 0f).toDouble(),
                longitude = prefs.getFloat("${effectivePrefix}city_lon", 0f).toDouble(),
                timezoneId = prefs.getString("${effectivePrefix}city_tz", "UTC") ?: "UTC"
            )
        } else {
            CityOption.DEFAULT
        }

        val themeName = prefs.getString("${effectivePrefix}theme", WidgetTheme.LIGHT.name)
        val theme = runCatching { WidgetTheme.valueOf(themeName ?: WidgetTheme.LIGHT.name) }
            .getOrDefault(WidgetTheme.LIGHT)

        val unitName = prefs.getString("${effectivePrefix}temp_unit", TemperatureUnit.CELSIUS.name)
        val unit = runCatching { TemperatureUnit.valueOf(unitName ?: TemperatureUnit.CELSIUS.name) }
            .getOrDefault(TemperatureUnit.CELSIUS)

        val timeFontSp = WidgetFontSizes.clampTime(
            prefs.getInt("${effectivePrefix}font_time_sp", WidgetFontSizes.TIME_DEFAULT_SP)
        )
        val placeFontSp = WidgetFontSizes.clampPlace(
            prefs.getInt("${effectivePrefix}font_place_sp", WidgetFontSizes.PLACE_DEFAULT_SP)
        )
        val dateFontSp = WidgetFontSizes.clampDate(
            prefs.getInt("${effectivePrefix}font_date_sp", WidgetFontSizes.DATE_DEFAULT_SP)
        )
        val weatherFontSp = WidgetFontSizes.clampWeather(
            prefs.getInt("${effectivePrefix}font_weather_sp", WidgetFontSizes.WEATHER_DEFAULT_SP)
        )
        val btcFontSp = WidgetFontSizes.clampBtc(
            prefs.getInt("${effectivePrefix}font_btc_sp", WidgetFontSizes.BTC_DEFAULT_SP)
        )
        val btcRefreshInterval = getBtcRefreshInterval()
        val locationRefreshInterval = getLocationRefreshInterval()

        return WidgetConfig(
            secondCity = secondCity,
            theme = theme,
            tempUnit = unit,
            timeFontSizeSp = timeFontSp,
            placeFontSizeSp = placeFontSp,
            dateFontSizeSp = dateFontSp,
            weatherFontSizeSp = weatherFontSp,
            btcFontSizeSp = btcFontSp,
            btcRefreshInterval = btcRefreshInterval,
            locationRefreshInterval = locationRefreshInterval
        )
    }

    fun getBtcRefreshInterval(): BtcRefreshInterval {
        val minutes = prefs.getLong(KEY_BTC_REFRESH_MINUTES, BtcRefreshInterval.DEFAULT.minutes)
        return BtcRefreshInterval.fromMinutes(minutes)
    }

    fun getLocationRefreshInterval(): LocationRefreshInterval {
        val minutes = prefs.getLong(KEY_LOCATION_REFRESH_MINUTES, LocationRefreshInterval.DEFAULT.minutes)
        return LocationRefreshInterval.fromMinutes(minutes)
    }

    fun saveConfig(config: WidgetConfig, appWidgetId: Int = DEFAULT_WIDGET_ID) {
        val editor = prefs.edit()
        writeConfigWithPrefix(editor, configPrefix(appWidgetId), config)
        // Always update default config too so newly pinned widgets inherit the user's latest preference.
        if (appWidgetId != DEFAULT_WIDGET_ID) {
            writeConfigWithPrefix(editor, configPrefix(DEFAULT_WIDGET_ID), config)
        }
        editor.putLong(KEY_BTC_REFRESH_MINUTES, config.btcRefreshInterval.minutes)
        editor.putLong(KEY_LOCATION_REFRESH_MINUTES, config.locationRefreshInterval.minutes)
        editor.apply()
    }

    fun deleteWidgetConfig(appWidgetId: Int) {
        val prefix = configPrefix(appWidgetId)
        prefs.edit()
            .remove("${prefix}city_name")
            .remove("${prefix}city_country")
            .remove("${prefix}city_region")
            .remove("${prefix}city_lat")
            .remove("${prefix}city_lon")
            .remove("${prefix}city_tz")
            .remove("${prefix}theme")
            .remove("${prefix}temp_unit")
            .remove("${prefix}font_time_sp")
            .remove("${prefix}font_place_sp")
            .remove("${prefix}font_date_sp")
            .remove("${prefix}font_weather_sp")
            .remove("${prefix}font_btc_sp")
            .apply()
    }

    private fun writeConfigWithPrefix(
        editor: SharedPreferences.Editor,
        prefix: String,
        config: WidgetConfig
    ) {
        editor
            .putString("${prefix}city_name", config.secondCity.name)
            .putString("${prefix}city_country", config.secondCity.country)
            .putString("${prefix}city_region", config.secondCity.region)
            .putFloat("${prefix}city_lat", config.secondCity.latitude.toFloat())
            .putFloat("${prefix}city_lon", config.secondCity.longitude.toFloat())
            .putString("${prefix}city_tz", config.secondCity.timezoneId)
            .putString("${prefix}theme", config.theme.name)
            .putString("${prefix}temp_unit", config.tempUnit.name)
            .putInt("${prefix}font_time_sp", WidgetFontSizes.clampTime(config.timeFontSizeSp))
            .putInt("${prefix}font_place_sp", WidgetFontSizes.clampPlace(config.placeFontSizeSp))
            .putInt("${prefix}font_date_sp", WidgetFontSizes.clampDate(config.dateFontSizeSp))
            .putInt("${prefix}font_weather_sp", WidgetFontSizes.clampWeather(config.weatherFontSizeSp))
            .putInt("${prefix}font_btc_sp", WidgetFontSizes.clampBtc(config.btcFontSizeSp))
    }

    fun saveCurrentLocation(location: ResolvedLocation) {
        prefs.edit()
            .putString(KEY_LOC_CITY, location.cityName)
            .putFloat(KEY_LOC_LAT, location.latitude.toFloat())
            .putFloat(KEY_LOC_LON, location.longitude.toFloat())
            .apply()
    }

    fun getCachedCurrentLocation(): ResolvedLocation? {
        if (!prefs.contains(KEY_LOC_LAT) || !prefs.contains(KEY_LOC_LON)) return null
        val lat = prefs.getFloat(KEY_LOC_LAT, 0f).toDouble()
        val lon = prefs.getFloat(KEY_LOC_LON, 0f).toDouble()
        val city = prefs.getString(KEY_LOC_CITY, null)
            ?: LocationResolver.fallbackCityFromTimezone()
        return ResolvedLocation(lat, lon, city)
    }

    fun saveWeatherForCoords(latitude: Double, longitude: Double, snapshot: WeatherSnapshot) {
        val key = weatherKey(latitude, longitude)
        prefs.edit()
            .putFloat("${key}_temp", snapshot.temperatureC.toFloat())
            .putInt("${key}_code", snapshot.weatherCode)
            .putBoolean("${key}_day", snapshot.isDay)
            .putString("${key}_tz", snapshot.timezoneId)
            .putLong(KEY_LAST_UPDATED, System.currentTimeMillis())
            .apply()
    }

    fun getWeatherForCoords(latitude: Double, longitude: Double): WeatherSnapshot? {
        val key = weatherKey(latitude, longitude)
        if (!prefs.contains("${key}_temp")) return null
        return WeatherSnapshot(
            temperatureC = prefs.getFloat("${key}_temp", 0f).toDouble(),
            weatherCode = prefs.getInt("${key}_code", -1),
            isDay = prefs.getBoolean("${key}_day", true),
            timezoneId = prefs.getString("${key}_tz", "UTC") ?: "UTC"
        )
    }

    fun saveBtcQuote(quote: BtcQuote) {
        val sparkCsv = quote.sparklinePoints.joinToString(",") {
            String.format(Locale.US, "%.2f", it)
        }
        prefs.edit()
            .putFloat(KEY_BTC_PRICE, quote.priceUsd.toFloat())
            .putFloat(KEY_BTC_PREV, quote.previousCloseUsd.toFloat())
            .putFloat(KEY_BTC_CHANGE, quote.changePercent.toFloat())
            .putString(KEY_BTC_SPARK, sparkCsv)
            .putLong(KEY_BTC_UPDATED, quote.updatedAtEpochMs)
            .putLong(KEY_LAST_UPDATED, quote.updatedAtEpochMs)
            .apply()
    }

    fun getCachedBtcQuote(): BtcQuote? {
        if (!prefs.contains(KEY_BTC_PRICE)) return null
        val price = prefs.getFloat(KEY_BTC_PRICE, 0f).toDouble()
        val prev = prefs.getFloat(KEY_BTC_PREV, price.toFloat()).toDouble()
        val change = prefs.getFloat(KEY_BTC_CHANGE, 0f).toDouble()
        val sparkRaw = prefs.getString(KEY_BTC_SPARK, "").orEmpty()
        val points = sparkRaw.split(',')
            .mapNotNull { it.trim().toDoubleOrNull() }
            .filter { it.isFinite() }
        val updated = prefs.getLong(KEY_BTC_UPDATED, 0L)
        return BtcQuote(
            priceUsd = price,
            previousCloseUsd = prev,
            changePercent = change,
            sparklinePoints = points,
            updatedAtEpochMs = updated
        )
    }

    fun buildWidgetState(context: Context, appWidgetId: Int = DEFAULT_WIDGET_ID): WidgetState {
        val config = getConfig(appWidgetId)
        val hasPerm = LocationResolver.hasLocationPermission(context)
        val cachedLoc = getCachedCurrentLocation()
        val currentWeather = cachedLoc?.let { getWeatherForCoords(it.latitude, it.longitude) }
        val secondWeather = getWeatherForCoords(config.secondCity.latitude, config.secondCity.longitude)
        val btc = getCachedBtcQuote()

        val currentCityLabel = when {
            cachedLoc != null -> cachedLoc.cityName
            !hasPerm -> "Enable Location"
            else -> LocationResolver.fallbackCityFromTimezone()
        }

        return WidgetState(
            currentCityName = currentCityLabel,
            currentLat = cachedLoc?.latitude,
            currentLon = cachedLoc?.longitude,
            currentWeather = currentWeather,
            secondCity = config.secondCity,
            secondWeather = secondWeather,
            btcQuote = btc,
            lastUpdatedEpochMs = prefs.getLong(KEY_LAST_UPDATED, 0L),
            locationPermissionMissing = !hasPerm && cachedLoc == null
        )
    }

    private fun configPrefix(appWidgetId: Int): String =
        if (appWidgetId == DEFAULT_WIDGET_ID) "default_" else "w_${appWidgetId}_"

    private fun weatherKey(lat: Double, lon: Double): String =
        String.format(Locale.US, "wx_%.2f_%.2f", lat, lon)

    companion object {
        private const val PREFS_NAME = "dual_city_btc_widget_prefs"
        const val DEFAULT_WIDGET_ID = AppWidgetManager.INVALID_APPWIDGET_ID

        private const val KEY_LOC_CITY = "loc_city"
        private const val KEY_LOC_LAT = "loc_lat"
        private const val KEY_LOC_LON = "loc_lon"

        private const val KEY_BTC_PRICE = "btc_price"
        private const val KEY_BTC_PREV = "btc_prev"
        private const val KEY_BTC_CHANGE = "btc_change"
        private const val KEY_BTC_SPARK = "btc_spark"
        private const val KEY_BTC_UPDATED = "btc_updated"
        private const val KEY_BTC_REFRESH_MINUTES = "btc_refresh_minutes"
        private const val KEY_LOCATION_REFRESH_MINUTES = "location_refresh_minutes"
        private const val KEY_LAST_UPDATED = "last_updated"
    }
}
