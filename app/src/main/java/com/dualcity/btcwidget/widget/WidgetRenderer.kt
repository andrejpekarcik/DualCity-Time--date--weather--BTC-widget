package com.dualcity.btcwidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.dualcity.btcwidget.R
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.model.WidgetConfig
import com.dualcity.btcwidget.model.WidgetFontSizes
import com.dualcity.btcwidget.model.WidgetFormatters
import com.dualcity.btcwidget.model.WidgetState
import com.dualcity.btcwidget.model.WidgetTheme
import com.dualcity.btcwidget.ui.WidgetConfigActivity
import kotlin.math.roundToInt

object WidgetRenderer {

    fun buildRemoteViews(
        context: Context,
        appWidgetId: Int,
        config: WidgetConfig,
        state: WidgetState
    ): RemoteViews {
        val layoutRes = when (config.theme) {
            WidgetTheme.LIGHT -> R.layout.widget_layout_light
            WidgetTheme.DARK -> R.layout.widget_layout_dark
        }
        val views = RemoteViews(context.packageName, layoutRes)

        // Apply custom per-element sizes (sp) to both cities, weather, and BTC ticker
        val timeSp = WidgetFontSizes.clampTime(config.timeFontSizeSp).toFloat()
        val placeSp = WidgetFontSizes.clampPlace(config.placeFontSizeSp).toFloat()
        val dateSp = WidgetFontSizes.clampDate(config.dateFontSizeSp).toFloat()
        val weatherSp = WidgetFontSizes.clampWeather(config.weatherFontSizeSp).toFloat()
        val btcSp = WidgetFontSizes.clampBtc(config.btcFontSizeSp).toFloat()

        views.setTextViewTextSize(R.id.city1_clock, TypedValue.COMPLEX_UNIT_SP, timeSp)
        views.setTextViewTextSize(R.id.city2_clock, TypedValue.COMPLEX_UNIT_SP, timeSp)
        views.setTextViewTextSize(R.id.city1_name, TypedValue.COMPLEX_UNIT_SP, placeSp)
        views.setTextViewTextSize(R.id.city2_name, TypedValue.COMPLEX_UNIT_SP, placeSp)
        views.setTextViewTextSize(R.id.city1_date, TypedValue.COMPLEX_UNIT_SP, dateSp)
        views.setTextViewTextSize(R.id.city2_date, TypedValue.COMPLEX_UNIT_SP, dateSp)
        views.setTextViewTextSize(R.id.city1_temp, TypedValue.COMPLEX_UNIT_SP, weatherSp)
        views.setTextViewTextSize(R.id.city2_temp, TypedValue.COMPLEX_UNIT_SP, weatherSp)

        views.setTextViewTextSize(R.id.btc_symbol, TypedValue.COMPLEX_UNIT_SP, btcSp)
        views.setTextViewTextSize(R.id.btc_price, TypedValue.COMPLEX_UNIT_SP, btcSp)
        views.setTextViewTextSize(R.id.btc_label, TypedValue.COMPLEX_UNIT_SP, (btcSp * 0.72f).coerceAtLeast(7f))
        views.setTextViewTextSize(R.id.btc_change, TypedValue.COMPLEX_UNIT_SP, (btcSp * 0.80f).coerceAtLeast(8f))

        val weatherIconDp = (weatherSp * 1.33f).coerceIn(12f, 48f)

        // City 1: Current location (uses device local timezone automatically via TextClock)
        views.setTextViewText(R.id.city1_name, state.currentCityName)
        val wx1 = state.currentWeather
        if (wx1 != null) {
            views.setTextViewText(
                R.id.city1_temp,
                WidgetFormatters.formatTemperature(wx1.temperatureC, config.tempUnit)
            )
            setScaledVectorIcon(
                context,
                views,
                R.id.city1_weather_icon,
                WeatherIconMapper.iconRes(wx1.weatherCode, wx1.isDay),
                weatherIconDp
            )
        } else {
            views.setTextViewText(R.id.city1_temp, "--°")
            setScaledVectorIcon(context, views, R.id.city1_weather_icon, R.drawable.ic_weather_unknown, weatherIconDp)
        }

        // City 2: User-selected city with live IANA timezone on TextClock
        val city2 = config.secondCity
        views.setTextViewText(R.id.city2_name, city2.name)
        val tz2 = state.secondWeather?.timezoneId?.takeIf { it.isNotBlank() } ?: city2.timezoneId
        views.setString(R.id.city2_clock, "setTimeZone", tz2)
        views.setString(R.id.city2_date, "setTimeZone", tz2)

        val wx2 = state.secondWeather
        if (wx2 != null) {
            views.setTextViewText(
                R.id.city2_temp,
                WidgetFormatters.formatTemperature(wx2.temperatureC, config.tempUnit)
            )
            setScaledVectorIcon(
                context,
                views,
                R.id.city2_weather_icon,
                WeatherIconMapper.iconRes(wx2.weatherCode, wx2.isDay),
                weatherIconDp
            )
        } else {
            views.setTextViewText(R.id.city2_temp, "--°")
            setScaledVectorIcon(context, views, R.id.city2_weather_icon, R.drawable.ic_weather_unknown, weatherIconDp)
        }

        // Bottom strip: BTC/USD price, daily % change, and 5-day sparkline
        val btc = state.btcQuote
        if (btc != null) {
            views.setTextViewText(R.id.btc_price, WidgetFormatters.formatBtcPrice(btc.priceUsd))
            views.setTextViewText(R.id.btc_change, WidgetFormatters.formatPercentChange(btc.changePercent))
            val isPositive = btc.changePercent >= 0.0
            views.setTextColor(R.id.btc_change, SparklineRenderer.sparkColor(isPositive, config.theme))

            if (btc.sparklinePoints.size >= 2) {
                val density = context.resources.displayMetrics.density
                val sparkW = ((btcSp * 3.85f).coerceIn(36f, 96f) * density).roundToInt().coerceAtLeast(36)
                val sparkH = ((btcSp * 1.43f).coerceIn(14f, 44f) * density).roundToInt().coerceAtLeast(16)
                val sparkBitmap = SparklineRenderer.renderBitmap(
                    values = btc.sparklinePoints,
                    isPositive = isPositive,
                    theme = config.theme,
                    widthPx = sparkW,
                    heightPx = sparkH
                )
                views.setImageViewBitmap(R.id.btc_sparkline, sparkBitmap)
                views.setViewVisibility(R.id.btc_sparkline, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.btc_sparkline, View.INVISIBLE)
            }
        } else {
            views.setTextViewText(R.id.btc_price, "$--")
            views.setTextViewText(R.id.btc_change, "--%")
            views.setViewVisibility(R.id.btc_sparkline, View.INVISIBLE)
        }

        // Tap top cities area -> open widget configuration / settings
        val configIntent = Intent(context, WidgetConfigActivity::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val configPendingIntent = PendingIntent.getActivity(
            context,
            appWidgetId.coerceAtLeast(0),
            configIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.top_cities_container, configPendingIntent)

        // Tap refresh button -> trigger immediate background refresh
        val refreshIntent = Intent(context, DualCityBtcWidgetProvider::class.java).apply {
            action = DualCityBtcWidgetProvider.ACTION_MANUAL_REFRESH
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        val refreshPendingIntent = PendingIntent.getBroadcast(
            context,
            10_000 + appWidgetId.coerceAtLeast(0),
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.btn_refresh, refreshPendingIntent)

        return views
    }

    fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
        val prefs = WidgetPreferences(context)
        val config = prefs.getConfig(appWidgetId)
        val state = prefs.buildWidgetState(context, appWidgetId)
        val views = buildRemoteViews(context, appWidgetId, config, state)
        manager.updateAppWidget(appWidgetId, views)
    }

    private fun setScaledVectorIcon(
        context: Context,
        views: RemoteViews,
        viewId: Int,
        @DrawableRes drawableRes: Int,
        sizeDp: Float
    ) {
        val drawable = ContextCompat.getDrawable(context, drawableRes)
        if (drawable == null) {
            views.setImageViewResource(viewId, drawableRes)
            return
        }
        val density = context.resources.displayMetrics.density
        val sizePx = (sizeDp * density).roundToInt().coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        views.setImageViewBitmap(viewId, bitmap)
    }
}
