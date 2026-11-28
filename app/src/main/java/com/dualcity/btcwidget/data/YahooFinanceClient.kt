package com.dualcity.btcwidget.data

import com.dualcity.btcwidget.model.BtcQuote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

object YahooFinanceClient {

    const val BTC_CHART_URL =
        "https://query2.finance.yahoo.com/v8/finance/chart/BTC-USD?interval=1d&range=5d"

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"

    suspend fun fetchBtcQuote(nowEpochMs: Long = System.currentTimeMillis()): Result<BtcQuote> =
        withContext(Dispatchers.IO) {
            runCatching {
                val connection = (URL(BTC_CHART_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        throw IllegalStateException("Yahoo Finance HTTP $code")
                    }
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    parseChartResponse(body, nowEpochMs)
                } finally {
                    connection.disconnect()
                }
            }
        }

    fun parseChartResponse(
        jsonBody: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): BtcQuote {
        val root = JsonParser.parseObject(jsonBody)
        val chart = root.obj("chart")
            ?: throw IllegalArgumentException("Missing 'chart' object in Yahoo Finance response")
        val results = chart.arr("result")
            ?: throw IllegalArgumentException("Missing 'result' array in Yahoo Finance response")
        @Suppress("UNCHECKED_CAST")
        val firstResult = results.firstOrNull() as? Map<String, Any?>
            ?: throw IllegalArgumentException("Empty 'result' array in Yahoo Finance response")

        val meta = firstResult.obj("meta")
            ?: throw IllegalArgumentException("Missing 'meta' object in Yahoo Finance response")

        val indicators = firstResult.obj("indicators")
        val quoteList = indicators?.arr("quote")
        @Suppress("UNCHECKED_CAST")
        val firstQuote = quoteList?.firstOrNull() as? Map<String, Any?>
        val rawCloses = firstQuote?.arr("close").orEmpty()
        val closes = rawCloses.mapNotNull { (it as? Number)?.toDouble() }.filter { it.isFinite() && it > 0.0 }
        val lastRawCloseWasNull = rawCloses.isNotEmpty() && rawCloses.last() == null

        val regularMarketPrice = meta.dbl("regularMarketPrice")?.takeIf { it.isFinite() && it > 0.0 }
            ?: closes.lastOrNull()
            ?: throw IllegalArgumentException("No valid BTC price found in response")

        // For range=5d&interval=1d, meta.previousClose (when present) or the prior daily close
        // represents the 1-day baseline, whereas chartPreviousClose is the close 5 days ago.
        val previousClose = meta.dbl("previousClose")?.takeIf { it.isFinite() && it > 0.0 }
            ?: when {
                lastRawCloseWasNull && closes.isNotEmpty() -> closes.last()
                closes.size >= 2 -> closes[closes.size - 2]
                else -> null
            }
            ?: meta.dbl("chartPreviousClose")?.takeIf { it.isFinite() && it > 0.0 }
            ?: regularMarketPrice

        val changePercent = if (previousClose > 0.0) {
            ((regularMarketPrice - previousClose) / previousClose) * 100.0
        } else {
            0.0
        }

        val sparkline = buildList {
            addAll(closes)
            if (isEmpty()) {
                add(previousClose)
                add(regularMarketPrice)
            } else if (lastRawCloseWasNull) {
                add(regularMarketPrice)
            } else if (abs(last() - regularMarketPrice) > 0.01) {
                set(lastIndex, regularMarketPrice)
            }
        }

        return BtcQuote(
            priceUsd = regularMarketPrice,
            previousCloseUsd = previousClose,
            changePercent = changePercent,
            sparklinePoints = sparkline,
            updatedAtEpochMs = nowEpochMs
        )
    }
}
