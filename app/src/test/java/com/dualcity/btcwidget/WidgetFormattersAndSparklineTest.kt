package com.dualcity.btcwidget

import com.dualcity.btcwidget.model.BtcRefreshInterval
import com.dualcity.btcwidget.model.LocationRefreshInterval
import com.dualcity.btcwidget.model.TemperatureUnit
import com.dualcity.btcwidget.model.WidgetFontSizes
import com.dualcity.btcwidget.model.WidgetFormatters
import com.dualcity.btcwidget.widget.SparklineRenderer
import com.dualcity.btcwidget.widget.WeatherIconMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetFormattersAndSparklineTest {

    @Test
    fun formatsTemperaturesInCelsiusAndFahrenheit() {
        assertEquals("0°", WidgetFormatters.formatTemperature(0.0, TemperatureUnit.CELSIUS))
        assertEquals("32°", WidgetFormatters.formatTemperature(0.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("21°", WidgetFormatters.formatTemperature(21.4, TemperatureUnit.CELSIUS))
        assertEquals("71°", WidgetFormatters.formatTemperature(21.4, TemperatureUnit.FAHRENHEIT))
        assertEquals("-5°", WidgetFormatters.formatTemperature(-4.6, TemperatureUnit.CELSIUS))
    }

    @Test
    fun formatsBtcPriceAndSignedPercent() {
        assertEquals("$96,421", WidgetFormatters.formatBtcPrice(96420.6))
        assertEquals("$96,420", WidgetFormatters.formatBtcPrice(96420.4))
        assertEquals("$850.25", WidgetFormatters.formatBtcPrice(850.25))
        assertEquals("+2.34%", WidgetFormatters.formatPercentChange(2.344))
        assertEquals("-1.18%", WidgetFormatters.formatPercentChange(-1.179))
        assertEquals("0.00%", WidgetFormatters.formatPercentChange(0.0))
    }

    @Test
    fun classifiesWmoWeatherCodesForDayAndNight() {
        assertEquals(WeatherIconMapper.WeatherKind.CLEAR_DAY, WeatherIconMapper.classify(0, isDay = true))
        assertEquals(WeatherIconMapper.WeatherKind.CLEAR_NIGHT, WeatherIconMapper.classify(0, isDay = false))
        assertEquals(WeatherIconMapper.WeatherKind.PARTLY_CLOUDY_NIGHT, WeatherIconMapper.classify(2, isDay = false))
        assertEquals(WeatherIconMapper.WeatherKind.RAIN, WeatherIconMapper.classify(63, isDay = true))
        assertEquals(WeatherIconMapper.WeatherKind.SNOW, WeatherIconMapper.classify(75, isDay = true))
        assertEquals(WeatherIconMapper.WeatherKind.THUNDERSTORM, WeatherIconMapper.classify(95, isDay = true))
    }

    @Test
    fun normalizesSparklinePointsIncludingFlatAndSinglePointSeries() {
        val rising = SparklineRenderer.normalizePoints(listOf(90.0, 95.0, 100.0))
        assertEquals(3, rising.size)
        assertEquals(0.0f, rising[0].x, 0.001f)
        assertEquals(1.0f, rising[0].y, 0.001f) // min value -> bottom
        assertEquals(0.5f, rising[1].x, 0.001f)
        assertEquals(0.5f, rising[1].y, 0.001f)
        assertEquals(1.0f, rising[2].x, 0.001f)
        assertEquals(0.0f, rising[2].y, 0.001f) // max value -> top

        val flat = SparklineRenderer.normalizePoints(listOf(50.0, 50.0, 50.0))
        assertTrue(flat.all { it.y == 0.5f })

        val single = SparklineRenderer.normalizePoints(listOf(42.0))
        assertEquals(2, single.size)
        assertEquals(0.5f, single[0].y, 0.001f)
        assertEquals(0.5f, single[1].y, 0.001f)
    }

    @Test
    fun clampsFontSizesForAllWidgetElementsWithinBounds() {
        assertEquals(64, WidgetFontSizes.TIME_MAX_SP)
        assertEquals(36, WidgetFontSizes.PLACE_MAX_SP)
        assertEquals(36, WidgetFontSizes.DATE_MAX_SP)
        assertEquals(36, WidgetFontSizes.WEATHER_MAX_SP)
        assertEquals(36, WidgetFontSizes.BTC_MAX_SP)

        assertEquals(WidgetFontSizes.TIME_MIN_SP, WidgetFontSizes.clampTime(4))
        assertEquals(WidgetFontSizes.TIME_MAX_SP, WidgetFontSizes.clampTime(99))
        assertEquals(48, WidgetFontSizes.clampTime(48))

        assertEquals(WidgetFontSizes.PLACE_MIN_SP, WidgetFontSizes.clampPlace(2))
        assertEquals(WidgetFontSizes.PLACE_MAX_SP, WidgetFontSizes.clampPlace(50))
        assertEquals(28, WidgetFontSizes.clampPlace(28))

        assertEquals(WidgetFontSizes.DATE_MIN_SP, WidgetFontSizes.clampDate(1))
        assertEquals(WidgetFontSizes.DATE_MAX_SP, WidgetFontSizes.clampDate(50))
        assertEquals(24, WidgetFontSizes.clampDate(24))

        assertEquals(WidgetFontSizes.WEATHER_MIN_SP, WidgetFontSizes.clampWeather(1))
        assertEquals(WidgetFontSizes.WEATHER_MAX_SP, WidgetFontSizes.clampWeather(60))
        assertEquals(20, WidgetFontSizes.clampWeather(20))

        assertEquals(WidgetFontSizes.BTC_MIN_SP, WidgetFontSizes.clampBtc(2))
        assertEquals(WidgetFontSizes.BTC_MAX_SP, WidgetFontSizes.clampBtc(60))
        assertEquals(22, WidgetFontSizes.clampBtc(22))
    }

    @Test
    fun resolvesBtcRefreshIntervalFromMinutesAndClassifiesSubPeriodic() {
        assertEquals(BtcRefreshInterval.MIN_1, BtcRefreshInterval.fromMinutes(1L))
        assertEquals(BtcRefreshInterval.MIN_3, BtcRefreshInterval.fromMinutes(3L))
        assertEquals(BtcRefreshInterval.MIN_5, BtcRefreshInterval.fromMinutes(5L))
        assertEquals(BtcRefreshInterval.MIN_15, BtcRefreshInterval.fromMinutes(15L))
        assertEquals(BtcRefreshInterval.MIN_30, BtcRefreshInterval.fromMinutes(30L))
        assertEquals(BtcRefreshInterval.HOUR_1, BtcRefreshInterval.fromMinutes(60L))
        assertEquals(BtcRefreshInterval.HOUR_3, BtcRefreshInterval.fromMinutes(180L))
        assertEquals(BtcRefreshInterval.HOUR_6, BtcRefreshInterval.fromMinutes(360L))
        assertEquals(BtcRefreshInterval.DEFAULT, BtcRefreshInterval.fromMinutes(999L))

        assertTrue(BtcRefreshInterval.MIN_1.isSubPeriodic)
        assertTrue(BtcRefreshInterval.MIN_3.isSubPeriodic)
        assertTrue(BtcRefreshInterval.MIN_5.isSubPeriodic)
        assertTrue(!BtcRefreshInterval.MIN_15.isSubPeriodic)
        assertTrue(!BtcRefreshInterval.MIN_30.isSubPeriodic)
    }

    @Test
    fun resolvesLocationRefreshIntervalFromMinutesAndClassifiesSubPeriodic() {
        assertEquals(LocationRefreshInterval.MIN_5, LocationRefreshInterval.fromMinutes(5L))
        assertEquals(LocationRefreshInterval.MIN_15, LocationRefreshInterval.fromMinutes(15L))
        assertEquals(LocationRefreshInterval.MIN_45, LocationRefreshInterval.fromMinutes(45L))
        assertEquals(LocationRefreshInterval.HOUR_1, LocationRefreshInterval.fromMinutes(60L))
        assertEquals(LocationRefreshInterval.HOUR_3, LocationRefreshInterval.fromMinutes(180L))
        assertEquals(LocationRefreshInterval.DEFAULT, LocationRefreshInterval.fromMinutes(999L))

        assertTrue(LocationRefreshInterval.MIN_5.isSubPeriodic)
        assertTrue(!LocationRefreshInterval.MIN_15.isSubPeriodic)
        assertTrue(!LocationRefreshInterval.MIN_45.isSubPeriodic)
    }
}
