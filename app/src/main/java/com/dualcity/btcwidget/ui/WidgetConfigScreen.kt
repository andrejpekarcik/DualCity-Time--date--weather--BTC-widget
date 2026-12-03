package com.dualcity.btcwidget.ui

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dualcity.btcwidget.data.LocationResolver
import com.dualcity.btcwidget.data.OpenMeteoClient
import com.dualcity.btcwidget.data.RefreshLogger
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.model.BtcRefreshInterval
import com.dualcity.btcwidget.model.LocationRefreshInterval
import com.dualcity.btcwidget.model.TemperatureUnit
import com.dualcity.btcwidget.model.WidgetConfig
import com.dualcity.btcwidget.model.WidgetFontSizes
import com.dualcity.btcwidget.model.WidgetTheme
import com.dualcity.btcwidget.worker.WidgetRefreshWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WidgetConfigScreen(
    appWidgetId: Int,
    isWidgetConfiguration: Boolean,
    onConfigChanged: (WidgetConfig) -> Unit,
    onBack: () -> Unit,
    onPinWidget: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val prefs = remember(context) { WidgetPreferences(context) }
    val scope = rememberCoroutineScope()

    var config by remember(appWidgetId) { mutableStateOf(prefs.getConfig(appWidgetId)) }
    var widgetState by remember(appWidgetId) { mutableStateOf(prefs.buildWidgetState(context, appWidgetId)) }
    var hasLocationPerm by remember { mutableStateOf(LocationResolver.hasLocationPermission(context)) }
    var isRefreshing by remember { mutableStateOf(false) }

    var cityInput by remember(appWidgetId) { mutableStateOf(config.secondCity.name) }
    var isResolvingCity by remember { mutableStateOf(false) }
    var cityStatusError by remember { mutableStateOf<String?>(null) }

    var showLogDialog by remember { mutableStateOf(false) }
    var logLines by remember { mutableStateOf(RefreshLogger.readLines(context)) }

    val exportLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = RefreshLogger.readFullText(context).ifBlank { "No refresh entries recorded yet.\n" }
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open output stream")
        }.isSuccess
        Toast.makeText(
            context,
            if (ok) "Refresh log downloaded" else "Failed to download refresh log",
            Toast.LENGTH_SHORT
        ).show()
    }

    val applyConfig: (WidgetConfig) -> Unit = { updated ->
        config = updated
        onConfigChanged(updated)
    }

    suspend fun resolveAndApplyCity(query: String): WidgetConfig {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            cityStatusError = null
            return config
        }
        isResolvingCity = true
        cityStatusError = null
        val matched = OpenMeteoClient.searchCities(trimmed, limit = 1)
            .getOrNull()
            ?.firstOrNull()
        isResolvingCity = false

        if (matched != null) {
            val updated = config.copy(secondCity = matched)
            applyConfig(updated)
            OpenMeteoClient.fetchCurrentWeather(matched.latitude, matched.longitude)
                .onSuccess { wx ->
                    prefs.saveWeatherForCoords(matched.latitude, matched.longitude, wx)
                    widgetState = widgetState.copy(secondCity = matched, secondWeather = wx)
                    onConfigChanged(updated)
                }
            return updated
        } else {
            cityStatusError = "City not found — keeping ${config.secondCity.name}"
            return config
        }
    }

    val flushCityAndRun: (afterFlush: () -> Unit) -> Unit = { afterFlush ->
        scope.launch {
            val trimmed = cityInput.trim()
            if (trimmed.length >= 2 && !trimmed.equals(config.secondCity.name, ignoreCase = true)) {
                resolveAndApplyCity(trimmed)
            }
            afterFlush()
        }
    }

    BackHandler(enabled = !isResolvingCity) {
        flushCityAndRun(onBack)
    }

    val triggerRefresh: () -> Unit = {
        scope.launch {
            isRefreshing = true
            prefs.saveConfig(config, appWidgetId)
            WidgetRefreshWorker.refreshAllData(context, requestFreshLocation = true)
            hasLocationPerm = LocationResolver.hasLocationPermission(context)
            widgetState = prefs.buildWidgetState(context, appWidgetId)
            logLines = RefreshLogger.readLines(context)
            isRefreshing = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        hasLocationPerm = granted || LocationResolver.hasLocationPermission(context)
        if (hasLocationPerm) {
            triggerRefresh()
        }
    }

    // Automatically refresh live weather & BTC when opening settings if cache is empty
    LaunchedEffect(Unit) {
        if (widgetState.btcQuote == null || widgetState.secondWeather == null) {
            triggerRefresh()
        }
    }

    // Debounced automatic lookup when user types a new city name
    LaunchedEffect(cityInput) {
        val trimmed = cityInput.trim()
        if (trimmed.length < 2 || trimmed.equals(config.secondCity.name, ignoreCase = true)) {
            cityStatusError = null
            isResolvingCity = false
            return@LaunchedEffect
        }
        delay(500L)
        resolveAndApplyCity(trimmed)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = { flushCityAndRun(onBack) },
                        enabled = !isResolvingCity
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Text(
                        text = if (isWidgetConfiguration) "Configure 4×2 Widget" else "DualCity BTC Widget",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    IconButton(
                        onClick = triggerRefresh,
                        enabled = !isRefreshing
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh data")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!isWidgetConfiguration && onPinWidget != null) {
                Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = { flushCityAndRun(onPinWidget) },
                            enabled = !isResolvingCity,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pin 4×2 Widget")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(modifier = Modifier.height(2.dp)) }

            // 1. Current Location Status Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "City 1: Current Location",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (hasLocationPerm) {
                                        "Detected: ${widgetState.currentCityName}"
                                    } else {
                                        "Grant location access for local weather"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!hasLocationPerm) {
                            Button(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                }
                            ) {
                                Text("Grant")
                            }
                        } else {
                            OutlinedButton(onClick = triggerRefresh, enabled = !isRefreshing) {
                                Text("Locate")
                            }
                        }
                    }
                }
            }

            // 2. Second City Textbox Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "City 2",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = cityInput,
                            onValueChange = { cityInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text("Enter city name (e.g. Tokyo, London)…") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                when {
                                    isResolvingCity -> CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    cityInput.isNotEmpty() -> IconButton(onClick = {
                                        cityInput = ""
                                        cityStatusError = null
                                    }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear city")
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { scope.launch { resolveAndApplyCity(cityInput) } }
                            )
                        )
                        val resolvedSummary = buildString {
                            append(config.secondCity.name)
                            if (config.secondCity.displaySubtitle.isNotBlank()) {
                                append(", ")
                                append(config.secondCity.displaySubtitle)
                            }
                            append(" · ")
                            append(config.secondCity.timezoneId)
                        }
                        Text(
                            text = cityStatusError ?: resolvedSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (cityStatusError != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 3. Appearance & Units Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Appearance & Units",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Widget Text Color", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = config.theme == WidgetTheme.LIGHT,
                                    onClick = { applyConfig(config.copy(theme = WidgetTheme.LIGHT)) },
                                    label = { Text("Light") }
                                )
                                FilterChip(
                                    selected = config.theme == WidgetTheme.DARK,
                                    onClick = { applyConfig(config.copy(theme = WidgetTheme.DARK)) },
                                    label = { Text("Dark") }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Temperature Unit", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = config.tempUnit == TemperatureUnit.CELSIUS,
                                    onClick = { applyConfig(config.copy(tempUnit = TemperatureUnit.CELSIUS)) },
                                    label = { Text("°C") }
                                )
                                FilterChip(
                                    selected = config.tempUnit == TemperatureUnit.FAHRENHEIT,
                                    onClick = { applyConfig(config.copy(tempUnit = TemperatureUnit.FAHRENHEIT)) },
                                    label = { Text("°F") }
                                )
                            }
                        }
                        Text(
                            text = "Clock format follows your Android system 12h/24h setting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 3b. Refresh Intervals Card (Location & BTC)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Refresh Intervals",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        Text(
                            text = "Location & Weather",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LocationRefreshInterval.entries.forEach { interval ->
                                FilterChip(
                                    selected = config.locationRefreshInterval == interval,
                                    onClick = {
                                        applyConfig(config.copy(locationRefreshInterval = interval))
                                    },
                                    label = { Text(interval.label) }
                                )
                            }
                        }

                        Text(
                            text = "BTC Price (Yahoo Finance)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BtcRefreshInterval.entries.forEach { interval ->
                                FilterChip(
                                    selected = config.btcRefreshInterval == interval,
                                    onClick = {
                                        applyConfig(config.copy(btcRefreshInterval = interval))
                                    },
                                    label = { Text(interval.label) }
                                )
                            }
                        }

                        val hasSubPeriodic = config.btcRefreshInterval.isSubPeriodic ||
                            config.locationRefreshInterval.isSubPeriodic
                        Text(
                            text = if (hasSubPeriodic) {
                                "Intervals under 15m use chained background sync; Android Doze may throttle while the screen is off."
                            } else {
                                "Background refresh cadence for location/weather and BTC/USD (tap ↻ on the widget anytime)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 4. Font Sizes Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Font Sizes",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = {
                                    applyConfig(
                                        config.copy(
                                            timeFontSizeSp = WidgetFontSizes.TIME_DEFAULT_SP,
                                            placeFontSizeSp = WidgetFontSizes.PLACE_DEFAULT_SP,
                                            dateFontSizeSp = WidgetFontSizes.DATE_DEFAULT_SP,
                                            weatherFontSizeSp = WidgetFontSizes.WEATHER_DEFAULT_SP,
                                            btcFontSizeSp = WidgetFontSizes.BTC_DEFAULT_SP
                                        )
                                    )
                                }
                            ) {
                                Text("Reset")
                            }
                        }

                        FontSizeSliderRow(
                            label = "Time",
                            valueSp = config.timeFontSizeSp,
                            minSp = WidgetFontSizes.TIME_MIN_SP,
                            maxSp = WidgetFontSizes.TIME_MAX_SP,
                            onValueChange = { applyConfig(config.copy(timeFontSizeSp = it)) }
                        )
                        FontSizeSliderRow(
                            label = "Place (city)",
                            valueSp = config.placeFontSizeSp,
                            minSp = WidgetFontSizes.PLACE_MIN_SP,
                            maxSp = WidgetFontSizes.PLACE_MAX_SP,
                            onValueChange = { applyConfig(config.copy(placeFontSizeSp = it)) }
                        )
                        FontSizeSliderRow(
                            label = "Day of week / date",
                            valueSp = config.dateFontSizeSp,
                            minSp = WidgetFontSizes.DATE_MIN_SP,
                            maxSp = WidgetFontSizes.DATE_MAX_SP,
                            onValueChange = { applyConfig(config.copy(dateFontSizeSp = it)) }
                        )
                        FontSizeSliderRow(
                            label = "Weather",
                            valueSp = config.weatherFontSizeSp,
                            minSp = WidgetFontSizes.WEATHER_MIN_SP,
                            maxSp = WidgetFontSizes.WEATHER_MAX_SP,
                            onValueChange = { applyConfig(config.copy(weatherFontSizeSp = it)) }
                        )
                        FontSizeSliderRow(
                            label = "BTC ticker",
                            valueSp = config.btcFontSizeSp,
                            minSp = WidgetFontSizes.BTC_MIN_SP,
                            maxSp = WidgetFontSizes.BTC_MAX_SP,
                            onValueChange = { applyConfig(config.copy(btcFontSizeSp = it)) }
                        )
                    }
                }
            }

            // 5. Refresh Log Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Refresh Log",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Logs date, time, and location for every refresh (${logLines.size} entries).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    logLines = RefreshLogger.readLines(context)
                                    showLogDialog = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("View Log")
                            }
                            Button(
                                onClick = {
                                    exportLogLauncher.launch(RefreshLogger.suggestedFileName())
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Download")
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showLogDialog) {
        val newestFirstText = remember(logLines) {
            if (logLines.isEmpty()) {
                "No refreshes logged yet. Tap the refresh icon above or wait for the next sync."
            } else {
                logLines.asReversed().joinToString("\n")
            }
        }
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = {
                Text(
                    text = "Refresh Log (${logLines.size})",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 380.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                ) {
                    Text(
                        text = newestFirstText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { exportLogLauncher.launch(RefreshLogger.suggestedFileName()) }
                ) {
                    Text("Download")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (logLines.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                RefreshLogger.clear(context)
                                logLines = emptyList()
                            }
                        ) {
                            Text("Clear")
                        }
                    }
                    TextButton(onClick = { showLogDialog = false }) {
                        Text("Close")
                    }
                }
            }
        )
    }
}

@Composable
private fun FontSizeSliderRow(
    label: String,
    valueSp: Int,
    minSp: Int,
    maxSp: Int,
    onValueChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "$valueSp sp",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = valueSp.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(minSp, maxSp)) },
            valueRange = minSp.toFloat()..maxSp.toFloat(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
