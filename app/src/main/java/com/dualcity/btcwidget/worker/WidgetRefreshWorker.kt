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
import com.dualcity.btcwidget.data.LocationResolver
import com.dualcity.btcwidget.data.OpenMeteoClient
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.data.YahooFinanceClient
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
        val succeeded = refreshAllData(applicationContext, requestFreshLocation = true)
        return if (succeeded) Result.success() else Result.retry()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "dual_city_btc_periodic_refresh"
        private const val IMMEDIATE_WORK_NAME = "dual_city_btc_immediate_refresh"

        fun schedulePeriodicRefresh(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
                30L,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancelPeriodicRefresh(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(PERIODIC_WORK_NAME)
        }

        fun enqueueImmediateRefresh(context: Context) {
            val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        suspend fun refreshAllData(
            context: Context,
            requestFreshLocation: Boolean
        ): Boolean = coroutineScope {
            val appContext = context.applicationContext
            val prefs = WidgetPreferences(appContext)

            // 1. Resolve current location (falling back to last cached coordinates in background)
            val resolvedLoc = LocationResolver.resolveCurrentLocation(
                appContext,
                requestFreshFix = requestFreshLocation
            ) ?: prefs.getCachedCurrentLocation()

            if (resolvedLoc != null) {
                prefs.saveCurrentLocation(resolvedLoc)
            }

            // 2. Collect unique coordinates for all active widgets + default config
            val manager = AppWidgetManager.getInstance(appContext)
            val widgetIds = manager.getAppWidgetIds(
                ComponentName(appContext, DualCityBtcWidgetProvider::class.java)
            )
            val secondCities = buildSet {
                add(prefs.getConfig(WidgetPreferences.DEFAULT_WIDGET_ID).secondCity)
                widgetIds.forEach { id -> add(prefs.getConfig(id).secondCity) }
            }

            // 3. Fetch City 1 weather, City 2 weather(s), and BTC/USD in parallel with fault isolation
            val city1Job = async {
                resolvedLoc?.let { loc ->
                    OpenMeteoClient.fetchCurrentWeather(loc.latitude, loc.longitude)
                        .onSuccess { weather ->
                            prefs.saveWeatherForCoords(loc.latitude, loc.longitude, weather)
                        }.isSuccess
                } ?: true
            }

            val city2Jobs = secondCities.map { city ->
                async {
                    OpenMeteoClient.fetchCurrentWeather(city.latitude, city.longitude)
                        .onSuccess { weather ->
                            prefs.saveWeatherForCoords(city.latitude, city.longitude, weather)
                        }.isSuccess
                }
            }

            val btcJob = async {
                YahooFinanceClient.fetchBtcQuote()
                    .onSuccess { quote -> prefs.saveBtcQuote(quote) }
                    .isSuccess
            }

            val results = buildList {
                add(city1Job.await())
                addAll(city2Jobs.awaitAll())
                add(btcJob.await())
            }

            // Always re-render widgets so any partial update (or fresh location) appears immediately
            DualCityBtcWidgetProvider.updateAllWidgets(appContext)
            results.any { it }
        }
    }
}
