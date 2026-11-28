package com.dualcity.btcwidget

import com.dualcity.btcwidget.data.CuratedCities
import com.dualcity.btcwidget.data.OpenMeteoClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenMeteoParserTest {

    @Test
    fun parsesCurrentForecastResponse() {
        val forecastJson = """
            {
              "latitude": 52.23,
              "longitude": 21.01,
              "timezone": "Europe/Warsaw",
              "current": {
                "time": "2026-11-28T11:00",
                "interval": 900,
                "temperature_2m": 7.4,
                "weather_code": 61,
                "is_day": 0
              }
            }
        """.trimIndent()

        val snapshot = OpenMeteoClient.parseForecastResponse(forecastJson)
        assertEquals(7.4, snapshot.temperatureC, 0.001)
        assertEquals(61, snapshot.weatherCode)
        assertFalse(snapshot.isDay)
        assertEquals("Europe/Warsaw", snapshot.timezoneId)
    }

    @Test
    fun parsesGeocodingSearchResults() {
        val geocodingJson = """
            {
              "results": [
                {
                  "id": 2950159,
                  "name": "Berlin",
                  "latitude": 52.52437,
                  "longitude": 13.41053,
                  "timezone": "Europe/Berlin",
                  "country": "Germany",
                  "admin1": "State of Berlin"
                },
                {
                  "id": 5083330,
                  "name": "Berlin",
                  "latitude": 44.46867,
                  "longitude": -71.18508,
                  "timezone": "America/New_York",
                  "country": "United States",
                  "admin1": "New Hampshire"
                }
              ]
            }
        """.trimIndent()

        val cities = OpenMeteoClient.parseGeocodingResponse(geocodingJson)
        assertEquals(2, cities.size)
        assertEquals("Berlin", cities[0].name)
        assertEquals("Germany", cities[0].country)
        assertEquals("Europe/Berlin", cities[0].timezoneId)
        assertEquals(52.52437, cities[0].latitude, 0.0001)
        assertEquals("New Hampshire, United States", cities[1].displaySubtitle)
    }

    @Test
    fun handlesEmptyGeocodingResponse() {
        val emptyJson = """{"generationtime_ms": 0.4}"""
        val cities = OpenMeteoClient.parseGeocodingResponse(emptyJson)
        assertTrue(cities.isEmpty())
    }

    @Test
    fun curatedCitiesContainsExpectedGlobalCitiesAndFiltersCaseInsensitively() {
        assertTrue(CuratedCities.ALL.size >= 35)
        val matches = CuratedCities.filterLocal("tokyo")
        assertEquals(1, matches.size)
        assertEquals("Asia/Tokyo", matches.first().timezoneId)
    }
}
