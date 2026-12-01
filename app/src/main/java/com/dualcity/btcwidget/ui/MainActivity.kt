package com.dualcity.btcwidget.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.widget.DualCityBtcWidgetProvider
import com.dualcity.btcwidget.worker.WidgetRefreshWorker

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            DualCityBtcTheme {
                WidgetConfigScreen(
                    appWidgetId = WidgetPreferences.DEFAULT_WIDGET_ID,
                    isWidgetConfiguration = false,
                    onConfigChanged = { config ->
                        val prefs = WidgetPreferences(this)
                        val manager = AppWidgetManager.getInstance(this)
                        val ids = manager.getAppWidgetIds(
                            ComponentName(this, DualCityBtcWidgetProvider::class.java)
                        )
                        prefs.saveConfig(config, WidgetPreferences.DEFAULT_WIDGET_ID)
                        ids.forEach { id -> prefs.saveConfig(config, id) }
                        DualCityBtcWidgetProvider.updateAllWidgets(this)
                        WidgetRefreshWorker.schedulePeriodicRefresh(this)
                    },
                    onBack = { finish() },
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
