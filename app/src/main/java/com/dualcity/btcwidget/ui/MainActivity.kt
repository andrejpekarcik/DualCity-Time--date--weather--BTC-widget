package com.dualcity.btcwidget.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.widget.DualCityBtcWidgetProvider
import com.dualcity.btcwidget.worker.WidgetRefreshWorker

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                WidgetConfigScreen(
                    appWidgetId = WidgetPreferences.DEFAULT_WIDGET_ID,
                    isWidgetConfiguration = false,
                    onSave = { config ->
                        val prefs = WidgetPreferences(this)
                        val manager = AppWidgetManager.getInstance(this)
                        val ids = manager.getAppWidgetIds(
                            ComponentName(this, DualCityBtcWidgetProvider::class.java)
                        )
                        prefs.saveConfig(config, WidgetPreferences.DEFAULT_WIDGET_ID)
                        // Also propagate to existing widget instances when editing from the main app
                        ids.forEach { id -> prefs.saveConfig(config, id) }
                        DualCityBtcWidgetProvider.updateAllWidgets(this)
                        WidgetRefreshWorker.schedulePeriodicRefresh(this)
                        WidgetRefreshWorker.enqueueImmediateRefresh(this)
                        Toast.makeText(this, "Widget settings saved", Toast.LENGTH_SHORT).show()
                    },
                    onPinWidget = {
                        requestPinHomeScreenWidget()
                    }
                )
            }
        }
    }

    private fun requestPinHomeScreenWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, DualCityBtcWidgetProvider::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(
                this,
                "Long-press your home screen and select Widgets → DualCity BTC Widget (4×2)",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
