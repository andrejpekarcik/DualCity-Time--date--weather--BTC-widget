# DualCity BTC Widget

An Android home screen widget (fixed **4×2**, fully transparent) displaying live **time, date, and weather for two cities** — your current location and a second city of your choice — along with the live **BTC/USD price**, daily percentage change, and a **5-day sparkline**.

```text
┌───────────────────────────────────────────────────────────┐
│ 📍 Warsaw          ☀ 21°     Tokyo                🌧 16°  │
│ 14:35                        22:35                        │
│ Sat, Nov 28                  Sat, Nov 28                  │
│                                                           │
│ ₿ BTC   $96,420   +2.34%   [ ▁▂▃▅▇ 5d sparkline ]      ↻  │
└───────────────────────────────────────────────────────────┘
```

## Features

- **Fixed 4×2 Transparent Home Screen Widget**:
  - `0%` transparent background (`@android:color/transparent`) locked to `4×2` cells (`resizeMode="none"`).
  - Configurable **Light** (white text with dark drop shadow) and **Dark** (charcoal text with light halo shadow) themes for crisp legibility on any wallpaper.
  - Separate resize sliders (with Reset) for **Time** (`14–64 sp`), **Place / city name** (`8–36 sp`), **Day of week / date** (`8–36 sp`), **Weather** (`8–36 sp`, scales temperature + icon), and **BTC ticker** (`8–36 sp`, scales price, change, and sparkline).
- **Dual-City Live Clocks & Dates**:
  - **City 1 (Current Location):** Uses your device's local time & date and resolves your city via Android `LocationManager` + `Geocoder` (no Google Play Services required) on a configurable refresh interval (`5m`, `15m`, `45m`, `1h`, `3h`, default `45m`).
  - **City 2 (Custom City):** Enter any city name in the textbox; automatically resolves coordinates, timezone, and live weather via the Open-Meteo Geocoding API.
  - Powered by native Android `TextClock` (with IANA timezone binding for City 2), automatically following your system **12h/24h** setting at zero background battery cost.
- **Live Weather Icons & Temperatures**:
  - Current temperature and day/night WMO weather icons for both cities from Open-Meteo.
  - Defaults to **°C**, toggleable to **°F** in widget settings.
- **BTC/USD Bottom Strip**:
  - Displays current BTC/USD price, color-coded daily `%` change (green/red), and an anti-aliased **5-day Canvas sparkline**.
  - One-tap manual refresh (`↻`) plus a configurable Yahoo Finance background refresh interval (`1m`, `3m`, `5m`, `15m`, `30m`, `1h`, `3h`, `6h`, default `30m`) via `WorkManager`.
- **Jetpack Compose Configuration UI (Dark Mode)**:
  - Every toggle, slider, and city change auto-saves immediately to the home screen widget.
  - Built-in **Refresh Log** (`refresh_log.txt`) recording date, time, and location on every refresh, with **View Log** and **Download** buttons in Settings.
  - One-tap **Pin 4×2 Widget** button (Android 8.0+ launchers) and tap-the-widget reconfiguration.

## Data Sources

| Data | Provider | Endpoint |
| --- | --- | --- |
| Weather (current temp, WMO code, day/night) | [Open-Meteo Forecast API](https://open-meteo.com/) | `https://api.open-meteo.com/v1/forecast?latitude={lat}&longitude={lon}&current=temperature_2m,weather_code,is_day&timezone=auto` |
| Worldwide city search | [Open-Meteo Geocoding API](https://open-meteo.com/en/docs/geocoding-api) | `https://geocoding-api.open-meteo.com/v1/search?name={query}&count=10&language=en&format=json` |
| BTC/USD price & 5-day chart | Yahoo Finance Chart API | `https://query2.finance.yahoo.com/v8/finance/chart/BTC-USD?interval=1d&range=5d` |

## Architecture

- **Widget surface (`RemoteViews` + XML):** Native `AppWidgetProvider` (`DualCityBtcWidgetProvider`) with dedicated Light/Dark transparent layouts (`widget_layout_light.xml`, `widget_layout_dark.xml`), `TextClock`, custom vector weather drawables, and `SparklineRenderer` (`Canvas` → `Bitmap`).
- **Settings & Launcher UI (Jetpack Compose Material 3):** `MainActivity` and `WidgetConfigActivity` share `WidgetConfigScreen`.
- **Networking & Parsing:** Native `HttpURLConnection` on `Dispatchers.IO` with a lightweight zero-dependency RFC 8259 JSON parser (`JsonParser`), so all response parsers run identically on Android and JVM unit tests.
- **Background Sync:** `WidgetRefreshWorker` (`WorkManager` `CoroutineWorker`) fetches City 1 weather, City 2 weather(s), and BTC/USD in parallel with fault isolation and `SharedPreferences` caching (`WidgetPreferences`).

## Project Structure

```text
app/src/
├── main/
│   ├── AndroidManifest.xml
│   ├── java/com/dualcity/btcwidget/
│   │   ├── data/
│   │   │   ├── JsonParser.kt             # Zero-dependency pure-Kotlin JSON parser
│   │   │   ├── LocationResolver.kt       # Native LocationManager + Geocoder resolver
│   │   │   ├── OpenMeteoClient.kt        # Forecast & Geocoding API client
│   │   │   ├── WidgetPreferences.kt      # Per-widget config & cached state
│   │   │   └── YahooFinanceClient.kt     # BTC-USD 5-day chart client & parser
│   │   ├── model/
│   │   │   └── WidgetModels.kt           # Domain models & temperature/price formatters
│   │   ├── ui/
│   │   │   ├── AppTheme.kt               # Dark Material 3 theme
│   │   │   ├── MainActivity.kt           # App entry point + Pin Widget action
│   │   │   ├── WidgetConfigActivity.kt   # AppWidget configuration activity
│   │   │   └── WidgetConfigScreen.kt     # Auto-saving Compose settings screen
│   │   ├── widget/
│   │   │   ├── DualCityBtcWidgetProvider.kt
│   │   │   ├── SparklineRenderer.kt      # Canvas 5-day sparkline renderer
│   │   │   ├── WeatherIconMapper.kt      # WMO code + day/night -> vector drawable
│   │   │   └── WidgetRenderer.kt         # RemoteViews binding & click intents
│   │   └── worker/
│   │       └── WidgetRefreshWorker.kt    # 30-min periodic + manual WorkManager sync
│   └── res/
│       ├── drawable/                     # 11 weather icons, pin, refresh, launcher icons
│       ├── layout/                       # widget_layout_light.xml & widget_layout_dark.xml
│       ├── mipmap-anydpi-v26/            # Adaptive launcher icons
│       ├── values/                       # strings.xml, themes.xml
│       └── xml/
│           └── dual_city_btc_widget_info.xml
└── test/java/com/dualcity/btcwidget/
    ├── OpenMeteoParserTest.kt
    ├── WidgetFormattersAndSparklineTest.kt
    └── YahooFinanceParserTest.kt
```

## Build, Test & Install

### Requirements
- **JDK 17 or 21** (Gradle 8.13 does not support JDK 25; `gradle.properties` pins `org.gradle.java.home=/home/ado/.jdks/jbr-21.0.11`, or set `JAVA_HOME` to your JDK 17/21 path on another machine)
- **Android SDK 35** (`minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`)

### Commands

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Install on a connected device or emulator
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Adding the Widget
1. Open **DualCity BTC Widget** and tap **Grant** to allow location access for City 1 weather (approximate/coarse location is sufficient).
2. Choose **Light** or **Dark** transparent text color and **°C** or **°F**.
3. Type your second city name in the **City 2** textbox.
4. Tap **Pin 4×2 Widget** (or long-press your home screen → **Widgets** → **DualCity BTC Widget**).
5. Tap the cities area of the widget anytime to reopen settings, or tap **`↻`** on the bottom right to refresh weather and BTC/USD immediately.

## Permissions

- `INTERNET` & `ACCESS_NETWORK_STATE`: Fetch weather/geocoding from Open-Meteo and BTC/USD data from Yahoo Finance.
- `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION`: Determine your current city and coordinates for City 1 weather (cached locally so background updates continue smoothly).
