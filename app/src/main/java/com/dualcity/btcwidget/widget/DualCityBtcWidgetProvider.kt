package com.dualcity.btcwidget.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.worker.WidgetRefreshWorker

class DualCityBtcWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            WidgetRenderer.updateWidget(context, appWidgetManager, widgetId)
        }
        WidgetRefreshWorker.schedulePeriodicRefresh(context)
        WidgetRefreshWorker.enqueueImmediateRefresh(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshWorker.schedulePeriodicRefresh(context)
        WidgetRefreshWorker.enqueueImmediateRefresh(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRefreshWorker.cancelPeriodicRefresh(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val prefs = WidgetPreferences(context)
        appWidgetIds.forEach { prefs.deleteWidgetConfig(it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_MANUAL_REFRESH) {
            updateAllWidgets(context)
            WidgetRefreshWorker.enqueueImmediateRefresh(context)
        }
    }

    companion object {
        const val ACTION_MANUAL_REFRESH = "com.dualcity.btcwidget.ACTION_MANUAL_REFRESH"

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, DualCityBtcWidgetProvider::class.java)
            )
            ids.forEach { widgetId ->
                WidgetRenderer.updateWidget(appContext, manager, widgetId)
            }
        }
    }
}
