package com.dualcity.btcwidget

import com.dualcity.btcwidget.data.RefreshLogger
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class RefreshLoggerTest {

    @Test
    fun formatsEntryWithDateTimeModeLocationAndDetail() {
        val dt = ZonedDateTime.of(2026, 12, 3, 15, 20, 14, 0, ZoneId.of("UTC"))
        val line = RefreshLogger.formatEntry(
            dateTime = dt,
            mode = "WEATHER",
            cityName = "Warsaw",
            latitude = 52.2297,
            longitude = 21.0122,
            detail = "7°C"
        )
        assertEquals("2026-12-03 15:20:14 | WEATHER | Warsaw (52.2297, 21.0122) | 7°C", line)
    }

    @Test
    fun formatsEntryGracefullyWhenLocationMissing() {
        val dt = ZonedDateTime.of(2026, 12, 3, 8, 5, 9, 0, ZoneId.of("UTC"))
        val line = RefreshLogger.formatEntry(
            dateTime = dt,
            mode = "BTC",
            cityName = null,
            latitude = null,
            longitude = null,
            detail = "$96,420"
        )
        assertEquals("2026-12-03 08:05:09 | BTC | Location unavailable | $96,420", line)
    }

    @Test
    fun trimsLogLinesToMostRecentEntries() {
        val lines = (1..10).map { "line-$it" }
        assertEquals(listOf("line-8", "line-9", "line-10"), RefreshLogger.trimLines(lines, maxLines = 3))
        assertEquals(lines, RefreshLogger.trimLines(lines, maxLines = 20))
    }
}
