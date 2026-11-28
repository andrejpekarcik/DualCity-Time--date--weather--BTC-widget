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

        // Default to CANCELED if user backs out of adding a new widget
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setContent {
            MaterialTheme {
                WidgetConfigScreen(
                    appWidgetId = appWidgetId,
                    isWidgetConfiguration = true,
                    onSave = { config ->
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
                        WidgetRefreshWorker.enqueueImmediateRefresh(this)

                        val resultIntent = Intent().apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        }
                        setResult(RESULT_OK, resultIntent)
                        finish()
                    }
                )
            }
        }
    }
}
