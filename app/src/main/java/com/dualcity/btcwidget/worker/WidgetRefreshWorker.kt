package com.dualcity.btcwidget.worker

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.dualcity.btcwidget.data.LocationResolver
import com.dualcity.btcwidget.data.OpenMeteoClient
import com.dualcity.btcwidget.data.RefreshLogger
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.data.YahooFinanceClient
import com.dualcity.btcwidget.model.BtcRefreshInterval
import com.dualcity.btcwidget.model.LocationRefreshInterval
import com.dualcity.btcwidget.model.WidgetFormatters
import com.dualcity.btcwidget.widget.DualCityBtcWidgetProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

class WidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val mode = inputData.getString(KEY_REFRESH_MODE) ?: MODE_ALL
        val succeeded = when (mode) {
            MODE_BTC -> {
                val ok = refreshBtcOnly(applicationContext)
                val interval = WidgetPreferences(applicationContext).getBtcRefreshInterval()
                if (interval.isSubPeriodic && hasActiveWidgets(applicationContext)) {
                    enqueueNextChainedBtcRefresh(applicationContext, interval)
                    return Result.success()
                }
                ok
            }
            MODE_WEATHER -> {
                val ok = refreshWeatherOnly(applicationContext, requestFreshLocation = true)
                val interval = WidgetPreferences(applicationContext).getLocationRefreshInterval()
                if (interval.isSubPeriodic && hasActiveWidgets(applicationContext)) {
                    enqueueNextChainedWeatherRefresh(applicationContext, interval)
                    return Result.success()
                }
                ok
            }
            else -> refreshAllData(applicationContext, requestFreshLocation = true)
        }
        return if (succeeded) Result.success() else Result.retry()
    }

    companion object {
        private const val LEGACY_PERIODIC_WORK_NAME = "dual_city_btc_periodic_refresh"
        private const val PERIODIC_WEATHER_WORK_NAME = "dual_city_btc_periodic_weather_refresh"
        private const val CHAINED_WEATHER_WORK_NAME = "dual_city_btc_chained_weather_refresh"
        private const val PERIODIC_BTC_WORK_NAME = "dual_city_btc_periodic_btc_refresh"
        private const val CHAINED_BTC_WORK_NAME = "dual_city_btc_chained_btc_refresh"
        private const val IMMEDIATE_WORK_NAME = "dual_city_btc_immediate_refresh"

        private const val KEY_REFRESH_MODE = "refresh_mode"
        private const val MODE_ALL = "ALL"
        private const val MODE_WEATHER = "WEATHER"
        private const val MODE_BTC = "BTC"

        fun schedulePeriodicRefresh(context: Context) {
            val appContext = context.applicationContext
            val workManager = WorkManager.getInstance(appContext)
            val prefs = WidgetPreferences(appContext)

            // Clean up legacy combined periodic work from earlier builds
            workManager.cancelUniqueWork(LEGACY_PERIODIC_WORK_NAME)

            scheduleWeatherRefresh(appContext, prefs.getLocationRefreshInterval())
            scheduleBtcRefresh(appContext, prefs.getBtcRefreshInterval())
        }

        fun scheduleWeatherRefresh(context: Context, interval: LocationRefreshInterval) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (interval.isSubPeriodic) {
                workManager.cancelUniqueWork(PERIODIC_WEATHER_WORK_NAME)
                enqueueNextChainedWeatherRefresh(context, interval)
            } else {
                workManager.cancelUniqueWork(CHAINED_WEATHER_WORK_NAME)
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val weatherRequest = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
                    interval.minutes,
                    TimeUnit.MINUTES
                )
                    .setConstraints(constraints)
                    .setInputData(workDataOf(KEY_REFRESH_MODE to MODE_WEATHER))
                    .build()

                workManager.enqueueUniquePeriodicWork(
                    PERIODIC_WEATHER_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    weatherRequest
                )
            }
        }

        fun scheduleBtcRefresh(context: Context, interval: BtcRefreshInterval) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (interval.isSubPeriodic) {
                workManager.cancelUniqueWork(PERIODIC_BTC_WORK_NAME)
                enqueueNextChainedBtcRefresh(context, interval)
            } else {
                workManager.cancelUniqueWork(CHAINED_BTC_WORK_NAME)
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val btcRequest = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
                    interval.minutes,
                    TimeUnit.MINUTES
                )
                    .setConstraints(constraints)
                    .setInputData(workDataOf(KEY_REFRESH_MODE to MODE_BTC))
                    .build()

                workManager.enqueueUniquePeriodicWork(
                    PERIODIC_BTC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    btcRequest
                )
            }
        }

        private fun enqueueNextChainedWeatherRefresh(
            context: Context,
            interval: LocationRefreshInterval
        ) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                .setInitialDelay(interval.minutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_REFRESH_MODE to MODE_WEATHER))
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                CHAINED_WEATHER_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        private fun enqueueNextChainedBtcRefresh(context: Context, interval: BtcRefreshInterval) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                .setInitialDelay(interval.minutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_REFRESH_MODE to MODE_BTC))
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                CHAINED_BTC_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        private fun hasActiveWidgets(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context.applicationContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(context.applicationContext, DualCityBtcWidgetProvider::class.java)
            )
            return ids.isNotEmpty()
        }

        fun cancelPeriodicRefresh(context: Context) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            workManager.cancelUniqueWork(LEGACY_PERIODIC_WORK_NAME)
            workManager.cancelUniqueWork(PERIODIC_WEATHER_WORK_NAME)
            workManager.cancelUniqueWork(CHAINED_WEATHER_WORK_NAME)
            workManager.cancelUniqueWork(PERIODIC_BTC_WORK_NAME)
            workManager.cancelUniqueWork(CHAINED_BTC_WORK_NAME)
        }

        fun enqueueImmediateRefresh(context: Context) {
            val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                .setInputData(workDataOf(KEY_REFRESH_MODE to MODE_ALL))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        suspend fun refreshBtcOnly(
            context: Context,
            writeLog: Boolean = true
        ): Boolean {
            val appContext = context.applicationContext
            val prefs = WidgetPreferences(appContext)
            val result = YahooFinanceClient.fetchBtcQuote()
            val quote = result.getOrNull()
            if (quote != null) {
                prefs.saveBtcQuote(quote)
            }
            if (writeLog) {
                val detail = if (quote != null) {
                    "${WidgetFormatters.formatBtcPrice(quote.priceUsd)} (${WidgetFormatters.formatPercentChange(quote.changePercent)})"
                } else {
                    "BTC fetch failed"
                }
                RefreshLogger.append(
                    context = appContext,
                    mode = MODE_BTC,
                    location = prefs.getCachedCurrentLocation(),
                    detail = detail
                )
            }
            DualCityBtcWidgetProvider.updateAllWidgets(appContext)
            return result.isSuccess
        }

        suspend fun refreshWeatherOnly(
            context: Context,
            requestFreshLocation: Boolean,
            writeLog: Boolean = true
        ): Boolean = coroutineScope {
            val appContext = context.applicationContext
            val prefs = WidgetPreferences(appContext)
            val maxAgeMs = prefs.getLocationRefreshInterval().minutes * 60_000L

            val resolvedLoc = LocationResolver.resolveCurrentLocation(
                appContext,
                requestFreshFix = requestFreshLocation,
                maxLocationAgeMs = maxAgeMs
            ) ?: prefs.getCachedCurrentLocation()

            if (resolvedLoc != null) {
                prefs.saveCurrentLocation(resolvedLoc)
            }

            val manager = AppWidgetManager.getInstance(appContext)
            val widgetIds = manager.getAppWidgetIds(
                ComponentName(appContext, DualCityBtcWidgetProvider::class.java)
            )
            val secondCities = buildSet {
                add(prefs.getConfig(WidgetPreferences.DEFAULT_WIDGET_ID).secondCity)
                widgetIds.forEach { id -> add(prefs.getConfig(id).secondCity) }
            }

            val city1Job = async {
                resolvedLoc?.let { loc ->
                    OpenMeteoClient.fetchCurrentWeather(loc.latitude, loc.longitude)
                        .onSuccess { weather ->
                            prefs.saveWeatherForCoords(loc.latitude, loc.longitude, weather)
                        }
                }
            }

            val city2Jobs = secondCities.map { city ->
                async {
                    OpenMeteoClient.fetchCurrentWeather(city.latitude, city.longitude)
                        .onSuccess { weather ->
                            prefs.saveWeatherForCoords(city.latitude, city.longitude, weather)
                        }.isSuccess
                }
            }

            val city1Result = city1Job.await()
            val city2Results = city2Jobs.awaitAll()
            val anySuccess = (city1Result?.isSuccess ?: true) || city2Results.any { it }

            if (writeLog) {
                val unit = prefs.getConfig().tempUnit
                val wx1 = city1Result?.getOrNull()
                val detail = wx1?.let { WidgetFormatters.formatTemperature(it.temperatureC, unit) }
                    ?: if (resolvedLoc == null) "no location fix" else "weather fetch failed"
                RefreshLogger.append(
                    context = appContext,
                    mode = MODE_WEATHER,
                    location = resolvedLoc,
                    detail = detail
                )
            }

            DualCityBtcWidgetProvider.updateAllWidgets(appContext)
            anySuccess
        }

        suspend fun refreshAllData(
            context: Context,
            requestFreshLocation: Boolean
        ): Boolean = coroutineScope {
            val appContext = context.applicationContext
            val weatherJob = async { refreshWeatherOnly(appContext, requestFreshLocation, writeLog = false) }
            val btcJob = async { refreshBtcOnly(appContext, writeLog = false) }
            val weatherOk = weatherJob.await()
            val btcOk = btcJob.await()

            val prefs = WidgetPreferences(appContext)
            val loc = prefs.getCachedCurrentLocation()
            val unit = prefs.getConfig().tempUnit
            val wxText = loc?.let { prefs.getWeatherForCoords(it.latitude, it.longitude) }
                ?.let { WidgetFormatters.formatTemperature(it.temperatureC, unit) }
            val btcText = prefs.getCachedBtcQuote()?.let { WidgetFormatters.formatBtcPrice(it.priceUsd) }
            val detail = listOfNotNull(wxText, btcText).joinToString(" | ").ifBlank { null }

            RefreshLogger.append(
                context = appContext,
                mode = MODE_ALL,
                location = loc,
                detail = detail
            )

            weatherOk || btcOk
        }
    }
}
