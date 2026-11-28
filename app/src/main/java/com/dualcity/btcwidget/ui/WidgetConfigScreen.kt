package com.dualcity.btcwidget.ui

import android.Manifest
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dualcity.btcwidget.R
import com.dualcity.btcwidget.data.CuratedCities
import com.dualcity.btcwidget.data.LocationResolver
import com.dualcity.btcwidget.data.OpenMeteoClient
import com.dualcity.btcwidget.data.WidgetPreferences
import com.dualcity.btcwidget.model.CityOption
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
    onSave: (WidgetConfig) -> Unit,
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

    var searchQuery by remember { mutableStateOf("") }
    var remoteCities by remember { mutableStateOf<List<CityOption>>(emptyList()) }
    var isSearchingRemote by remember { mutableStateOf(false) }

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

    // Debounced live city search via Open-Meteo Geocoding API
    LaunchedEffect(searchQuery) {
        val trimmed = searchQuery.trim()
        if (trimmed.length < 2) {
            remoteCities = emptyList()
            isSearchingRemote = false
            return@LaunchedEffect
        }
        isSearchingRemote = true
        delay(400L)
        OpenMeteoClient.searchCities(trimmed)
            .onSuccess { remoteCities = it }
            .onFailure { remoteCities = emptyList() }
        isSearchingRemote = false
    }

    val displayedCities = remember(searchQuery, remoteCities) {
        val local = CuratedCities.filterLocal(searchQuery)
        if (searchQuery.trim().length < 2) {
            local
        } else {
            val seen = LinkedHashMap<String, CityOption>()
            local.forEach { c -> seen["${c.name.lowercase()}_${c.country.lowercase()}"] = c }
            remoteCities.forEach { c ->
                seen.putIfAbsent("${c.name.lowercase()}_${c.country.lowercase()}", c)
            }
            seen.values.toList()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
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
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isWidgetConfiguration && onPinWidget != null) {
                        OutlinedButton(
                            onClick = {
                                onSave(config)
                                onPinWidget()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pin 4×2 Widget")
                        }
                    }
                    Button(
                        onClick = { onSave(config) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isWidgetConfiguration) "Save & Apply" else "Save Settings")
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
                                        config = config.copy(theme = WidgetTheme.LIGHT)
                                        previewDarkBackdrop = true
                                    },
                                    label = { Text("Light") }
                                )
                                FilterChip(
                                    selected = config.theme == WidgetTheme.DARK,
                                    onClick = {
                                        config = config.copy(theme = WidgetTheme.DARK)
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
                                    onClick = { config = config.copy(tempUnit = TemperatureUnit.CELSIUS) },
                                    label = { Text("°C") }
                                )
                                FilterChip(
                                    selected = config.tempUnit == TemperatureUnit.FAHRENHEIT,
                                    onClick = { config = config.copy(tempUnit = TemperatureUnit.FAHRENHEIT) },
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
                                    config = config.copy(
                                        timeFontSizeSp = WidgetFontSizes.TIME_DEFAULT_SP,
                                        placeFontSizeSp = WidgetFontSizes.PLACE_DEFAULT_SP,
                                        dateFontSizeSp = WidgetFontSizes.DATE_DEFAULT_SP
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
                            onValueChange = { config = config.copy(timeFontSizeSp = it) }
                        )
                        FontSizeSliderRow(
                            label = "Place (city)",
                            valueSp = config.placeFontSizeSp,
                            minSp = WidgetFontSizes.PLACE_MIN_SP,
                            maxSp = WidgetFontSizes.PLACE_MAX_SP,
                            onValueChange = { config = config.copy(placeFontSizeSp = it) }
                        )
                        FontSizeSliderRow(
                            label = "Day of week / date",
                            valueSp = config.dateFontSizeSp,
                            minSp = WidgetFontSizes.DATE_MIN_SP,
                            maxSp = WidgetFontSizes.DATE_MAX_SP,
                            onValueChange = { config = config.copy(dateFontSizeSp = it) }
                        )
                    }
                }
            }

            // 4. Second City Header & Search Input
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "City 2: ${config.secondCity.name} (${config.secondCity.timezoneId})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Search curated list or any city worldwide…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            when {
                                isSearchingRemote -> CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                searchQuery.isNotEmpty() -> IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                }
                            }
                        }
                    )
                }
            }

            // 5. City List (Curated + Open-Meteo Geocoding results)
            items(
                items = displayedCities,
                key = { "${it.name}_${it.latitude}_${it.longitude}" }
            ) { city ->
                val isSelected = city.name == config.secondCity.name &&
                    city.timezoneId == config.secondCity.timezoneId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable {
                            config = config.copy(secondCity = city)
                            scope.launch {
                                OpenMeteoClient.fetchCurrentWeather(city.latitude, city.longitude)
                                    .onSuccess { wx ->
                                        prefs.saveWeatherForCoords(city.latitude, city.longitude, wx)
                                        widgetState = widgetState.copy(
                                            secondCity = city,
                                            secondWeather = wx
                                        )
                                    }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = city.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            if (city.displaySubtitle.isNotBlank()) {
                                append(city.displaySubtitle)
                                append(" · ")
                            }
                            append(city.timezoneId)
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
    val dividerColor = if (isLightText) Color(0x55FFFFFF) else Color(0x55111827)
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
                        Icon(
                            painter = painterResource(WeatherIconMapper.iconRes(wx1?.weatherCode, wx1?.isDay ?: true)),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = wx1?.let { WidgetFormatters.formatTemperature(it.temperatureC, config.tempUnit) } ?: "21°",
                            style = TextStyle(color = primaryColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, shadow = shadow)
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

                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .width(1.dp)
                        .height(58.dp)
                        .background(dividerColor)
                )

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
                        Icon(
                            painter = painterResource(WeatherIconMapper.iconRes(wx2?.weatherCode, wx2?.isDay ?: true)),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = wx2?.let { WidgetFormatters.formatTemperature(it.temperatureC, config.tempUnit) } ?: "16°",
                            style = TextStyle(color = primaryColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, shadow = shadow)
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .height(1.dp)
                    .background(dividerColor)
            )

            // Bottom BTC/USD row
            val btc = state.btcQuote
            val btcPrice = btc?.let { WidgetFormatters.formatBtcPrice(it.priceUsd) } ?: "$96,420"
            val btcChange = btc?.let { WidgetFormatters.formatPercentChange(it.changePercent) } ?: "+2.34%"
            val isPositive = (btc?.changePercent ?: 2.34) >= 0.0
            val sparkPoints = btc?.sparklinePoints?.takeIf { it.size >= 2 }
                ?: listOf(91200.0, 92400.0, 91900.0, 94200.0, 96420.0)
            val changeColor = Color(SparklineRenderer.sparkColor(isPositive, config.theme))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "₿",
                    style = TextStyle(
                        color = if (isLightText) Color(0xFFF7931A) else Color(0xFFD97706),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = shadow
                    )
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "BTC",
                    style = TextStyle(color = secondaryColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, shadow = shadow)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = btcPrice,
                    style = TextStyle(color = primaryColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, shadow = shadow)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = btcChange,
                    style = TextStyle(color = changeColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, shadow = shadow)
                )
                Spacer(modifier = Modifier.weight(1f))

                PreviewSparkline(
                    values = sparkPoints,
                    strokeColor = changeColor,
                    modifier = Modifier.size(width = 54.dp, height = 20.dp)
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
            steps = (maxSp - minSp - 1).coerceAtLeast(0),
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
