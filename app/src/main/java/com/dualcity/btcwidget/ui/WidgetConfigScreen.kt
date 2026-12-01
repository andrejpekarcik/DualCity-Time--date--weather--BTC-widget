package com.dualcity.btcwidget.ui

import android.Manifest
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dualcity.btcwidget.R
import com.dualcity.btcwidget.data.LocationResolver
import com.dualcity.btcwidget.data.OpenMeteoClient
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.model.TemperatureUnit
import com.dualcity.btcwidget.model.WidgetConfig
import com.dualcity.btcwidget.model.WidgetFontSizes
import com.dualcity.btcwidget.model.WidgetFormatters
import com.dualcity.btcwidget.model.WidgetState
import com.dualcity.btcwidget.model.WidgetTheme
import com.dualcity.btcwidget.widget.SparklineRenderer
import com.dualcity.btcwidget.widget.WeatherIconMapper
import com.dualcity.btcwidget.worker.WidgetRefreshWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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
    var previewDarkBackdrop by remember { mutableStateOf(config.theme == WidgetTheme.LIGHT) }

    var cityInput by remember(appWidgetId) { mutableStateOf(config.secondCity.name) }
    var isResolvingCity by remember { mutableStateOf(false) }
    var cityStatusError by remember { mutableStateOf<String?>(null) }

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
            // 1. Live Transparent 4x2 Preview Card
            item {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live 4×2 Transparent Preview",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = previewDarkBackdrop,
                            onClick = { previewDarkBackdrop = true },
                            label = { Text("Dark Wallpaper", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = !previewDarkBackdrop,
                            onClick = { previewDarkBackdrop = false },
                            label = { Text("Light Wallpaper", fontSize = 11.sp) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                TransparentWidgetPreview(
                    config = config,
                    state = widgetState,
                    darkBackdrop = previewDarkBackdrop
                )
            }

            // 2. Current Location Status Card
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

            // 2b. Second City Textbox Card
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
                                    onClick = {
                                        applyConfig(config.copy(theme = WidgetTheme.LIGHT))
                                        previewDarkBackdrop = true
                                    },
                                    label = { Text("Light") }
                                )
                                FilterChip(
                                    selected = config.theme == WidgetTheme.DARK,
                                    onClick = {
                                        applyConfig(config.copy(theme = WidgetTheme.DARK))
                                        previewDarkBackdrop = false
                                    },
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

            // 3b. Font Sizes Card (Time, Place, Day of Week / Date)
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

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun TransparentWidgetPreview(
    config: WidgetConfig,
    state: WidgetState,
    darkBackdrop: Boolean
) {
    val context = LocalContext.current
    val is24h = remember(context) { DateFormat.is24HourFormat(context) }
    val timePattern = if (is24h) "HH:mm" else "h:mm a"
    val timeFormatter = remember(timePattern) { DateTimeFormatter.ofPattern(timePattern, Locale.getDefault()) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()) }

    val nowLocal = remember { ZonedDateTime.now() }
    val nowCity2 = remember(config.secondCity.timezoneId) {
        val zone = runCatching { ZoneId.of(config.secondCity.timezoneId) }.getOrDefault(ZoneId.of("UTC"))
        ZonedDateTime.now(zone)
    }

    val isLightText = config.theme == WidgetTheme.LIGHT
    val primaryColor = if (isLightText) Color.White else Color(0xFF111827)
    val secondaryColor = if (isLightText) Color(0xE6FFFFFF) else Color(0xDD1F2937)
    val shadow = Shadow(
        color = if (isLightText) Color(0xCC000000) else Color(0xCCFFFFFF),
        offset = Offset(0f, 2f),
        blurRadius = 6f
    )

    val backdropBrush = if (darkBackdrop) {
        Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF1E3A5F), Color(0xFF312E81)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFE0F2FE), Color(0xFFFDE68A), Color(0xFFFBCFE8)))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(backdropBrush)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top two cities
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // City 1
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_location_pin),
                            contentDescription = null,
                            tint = secondaryColor,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = state.currentCityName,
                            style = TextStyle(color = primaryColor, fontSize = config.placeFontSizeSp.sp, fontWeight = FontWeight.Bold, shadow = shadow),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val wx1 = state.currentWeather
                        val weatherIconSize = (config.weatherFontSizeSp * 1.33f).coerceIn(12f, 48f).dp
                        Icon(
                            painter = painterResource(WeatherIconMapper.iconRes(wx1?.weatherCode, wx1?.isDay ?: true)),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(weatherIconSize)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = wx1?.let { WidgetFormatters.formatTemperature(it.temperatureC, config.tempUnit) } ?: "21°",
                            style = TextStyle(color = primaryColor, fontSize = config.weatherFontSizeSp.sp, fontWeight = FontWeight.Bold, shadow = shadow)
                        )
                    }
                    Text(
                        text = nowLocal.format(timeFormatter),
                        style = TextStyle(color = primaryColor, fontSize = config.timeFontSizeSp.sp, fontWeight = FontWeight.Bold, shadow = shadow),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = nowLocal.format(dateFormatter),
                        style = TextStyle(color = secondaryColor, fontSize = config.dateFontSizeSp.sp, shadow = shadow),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                // City 2
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = config.secondCity.name,
                            style = TextStyle(color = primaryColor, fontSize = config.placeFontSizeSp.sp, fontWeight = FontWeight.Bold, shadow = shadow),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val wx2 = state.secondWeather
                        val weatherIconSize = (config.weatherFontSizeSp * 1.33f).coerceIn(12f, 48f).dp
                        Icon(
                            painter = painterResource(WeatherIconMapper.iconRes(wx2?.weatherCode, wx2?.isDay ?: true)),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(weatherIconSize)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = wx2?.let { WidgetFormatters.formatTemperature(it.temperatureC, config.tempUnit) } ?: "16°",
                            style = TextStyle(color = primaryColor, fontSize = config.weatherFontSizeSp.sp, fontWeight = FontWeight.Bold, shadow = shadow)
                        )
                    }
                    Text(
                        text = nowCity2.format(timeFormatter),
                        style = TextStyle(color = primaryColor, fontSize = config.timeFontSizeSp.sp, fontWeight = FontWeight.Bold, shadow = shadow),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = nowCity2.format(dateFormatter),
                        style = TextStyle(color = secondaryColor, fontSize = config.dateFontSizeSp.sp, shadow = shadow),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Bottom BTC/USD row
            val btc = state.btcQuote
            val btcPrice = btc?.let { WidgetFormatters.formatBtcPrice(it.priceUsd) } ?: "$96,420"
            val btcChange = btc?.let { WidgetFormatters.formatPercentChange(it.changePercent) } ?: "+2.34%"
            val isPositive = (btc?.changePercent ?: 2.34) >= 0.0
            val sparkPoints = btc?.sparklinePoints?.takeIf { it.size >= 2 }
                ?: listOf(91200.0, 92400.0, 91900.0, 94200.0, 96420.0)
            val changeColor = Color(SparklineRenderer.sparkColor(isPositive, config.theme))

            val btcSp = config.btcFontSizeSp.toFloat()
            val btcLabelSp = (btcSp * 0.72f).coerceAtLeast(7f)
            val btcChangeSp = (btcSp * 0.80f).coerceAtLeast(8f)
            val sparkW = (btcSp * 3.85f).coerceIn(36f, 96f).dp
            val sparkH = (btcSp * 1.43f).coerceIn(14f, 44f).dp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "₿",
                    style = TextStyle(
                        color = if (isLightText) Color(0xFFF7931A) else Color(0xFFD97706),
                        fontSize = btcSp.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = shadow
                    )
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "BTC",
                    style = TextStyle(color = secondaryColor, fontSize = btcLabelSp.sp, fontWeight = FontWeight.Bold, shadow = shadow)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = btcPrice,
                    style = TextStyle(color = primaryColor, fontSize = btcSp.sp, fontWeight = FontWeight.Bold, shadow = shadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = btcChange,
                    style = TextStyle(color = changeColor, fontSize = btcChangeSp.sp, fontWeight = FontWeight.Bold, shadow = shadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.weight(1f))

                PreviewSparkline(
                    values = sparkPoints,
                    strokeColor = changeColor,
                    modifier = Modifier.size(width = sparkW, height = sparkH)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = null,
                    tint = secondaryColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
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

@Composable
private fun PreviewSparkline(
    values: List<Double>,
    strokeColor: Color,
    modifier: Modifier = Modifier
) {
    val normalized = remember(values) { SparklineRenderer.normalizePoints(values) }
    Canvas(modifier = modifier) {
        if (normalized.size < 2) return@Canvas
        val pad = 3f
        val w = (size.width - pad * 2f).coerceAtLeast(1f)
        val h = (size.height - pad * 2f).coerceAtLeast(1f)
        val path = Path()
        var lastX = pad
        var lastY = pad
        normalized.forEachIndexed { idx, pt ->
            val x = pad + pt.x * w
            val y = pad + pt.y * h
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            lastX = x
            lastY = y
        }
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(color = strokeColor, radius = 3.5f, center = Offset(lastX, lastY))
    }
}
