package com.dualcity.btcwidget

import com.dualcity.btcwidget.data.YahooFinanceClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YahooFinanceParserTest {

    @Test
    fun parsesFiveDayBtcChartPayloadWithDailyChangeAndSparkline() {
        val sampleJson = """
            {
              "chart": {
                "result": [
                  {
                    "meta": {
                      "currency": "USD",
                      "symbol": "BTC-USD",
                      "regularMarketPrice": 96420.5,
                      "chartPreviousClose": 89000.0
                    },
                    "timestamp": [1732406400, 1732492800, 1732579200, 1732665600, 1732752000],
                    "indicators": {
                      "quote": [
                        {
                          "close": [91200.0, 92400.0, 93100.0, 94210.0, 96420.5]
                        }
                      ]
                    }
                  }
                ],
                "error": null
              }
            }
        """.trimIndent()

        val quote = YahooFinanceClient.parseChartResponse(sampleJson, nowEpochMs = 1_700_000_000_000L)

        assertEquals(96420.5, quote.priceUsd, 0.001)
        // Daily previous close should use prior day's close (94210.0), not 5-day-old chartPreviousClose
        assertEquals(94210.0, quote.previousCloseUsd, 0.001)
        val expectedPct = ((96420.5 - 94210.0) / 94210.0) * 100.0
        assertEquals(expectedPct, quote.changePercent, 0.0001)
        assertEquals(listOf(91200.0, 92400.0, 93100.0, 94210.0, 96420.5), quote.sparklinePoints)
        assertEquals(1_700_000_000_000L, quote.updatedAtEpochMs)
    }

    @Test
    fun handlesNullTailCloseAndNegativeChange() {
        val sampleJson = """
            {
              "chart": {
                "result": [
                  {
                    "meta": {
                      "regularMarketPrice": 90000.0,
                      "chartPreviousClose": 95000.0
                    },
                    "indicators": {
                      "quote": [
                        {
                          "close": [94000.0, null, 92000.0, 93000.0, null]
                        }
                      ]
                    }
                  }
                ],
                "error": null
              }
            }
        """.trimIndent()

        val quote = YahooFinanceClient.parseChartResponse(sampleJson, nowEpochMs = 42L)

        assertEquals(90000.0, quote.priceUsd, 0.001)
        assertEquals(93000.0, quote.previousCloseUsd, 0.001)
        assertTrue(quote.changePercent < 0.0)
        assertEquals(listOf(94000.0, 92000.0, 93000.0, 90000.0), quote.sparklinePoints)
    }

    @Test
    fun prefersExplicitPreviousCloseWhenProvided() {
        val sampleJson = """
            {
              "chart": {
                "result": [
                  {
                    "meta": {
                      "regularMarketPrice": 100000.0,
                      "previousClose": 98000.0,
                      "chartPreviousClose": 90000.0
                    },
                    "indicators": {
                      "quote": [
                        {
                          "close": [91000.0, 95000.0, 99999.0]
                        }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val quote = YahooFinanceClient.parseChartResponse(sampleJson)
        assertEquals(98000.0, quote.previousCloseUsd, 0.001)
        assertEquals(((100000.0 - 98000.0) / 98000.0) * 100.0, quote.changePercent, 0.0001)
        assertEquals(100000.0, quote.sparklinePoints.last(), 0.001)
    }
}
