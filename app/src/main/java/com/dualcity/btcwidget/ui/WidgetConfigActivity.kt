package com.dualcity.btcwidget.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.widget.DualCityBtcWidgetProvider
import com.dualcity.btcwidget.widget.WidgetRenderer
import com.dualcity.btcwidget.worker.WidgetRefreshWorker

class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        // Settings auto-save immediately, so mark configuration OK up front so Back keeps the widget
        val resultIntent = Intent().apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        setResult(RESULT_OK, resultIntent)

        // Ensure a newly added widget renders and schedules background sync right away
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetRenderer.updateWidget(this, AppWidgetManager.getInstance(this), appWidgetId)
        }
        WidgetRefreshWorker.schedulePeriodicRefresh(this)
        WidgetRefreshWorker.enqueueImmediateRefresh(this)

        setContent {
            MaterialTheme {
                WidgetConfigScreen(
                    appWidgetId = appWidgetId,
                    isWidgetConfiguration = true,
                    onConfigChanged = { config ->
                        val prefs = WidgetPreferences(this)
                        prefs.saveConfig(config, appWidgetId)
                        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            WidgetRenderer.updateWidget(
                                this,
                                AppWidgetManager.getInstance(this),
                                appWidgetId
                            )
                        } else {
                            DualCityBtcWidgetProvider.updateAllWidgets(this)
                        }
                        WidgetRefreshWorker.schedulePeriodicRefresh(this)
                    },
                    onBack = { finish() }
                )
            }
        }
    }
}
