package com.dualcity.btcwidget.data

import com.dualcity.btcwidget.model.CityOption

object CuratedCities {

    val DEFAULT_SECOND_CITY = CityOption(
        name = "New York",
        country = "United States",
        region = "New York",
        latitude = 40.7128,
        longitude = -74.0060,
        timezoneId = "America/New_York"
    )

    val ALL: List<CityOption> = listOf(
        // Americas
        DEFAULT_SECOND_CITY,
        CityOption("Los Angeles", "United States", "California", 34.0522, -118.2437, "America/Los_Angeles"),
        CityOption("San Francisco", "United States", "California", 37.7749, -122.4194, "America/Los_Angeles"),
        CityOption("Chicago", "United States", "Illinois", 41.8781, -87.6298, "America/Chicago"),
        CityOption("Miami", "United States", "Florida", 25.7617, -80.1918, "America/New_York"),
        CityOption("Toronto", "Canada", "Ontario", 43.6532, -79.3832, "America/Toronto"),
        CityOption("Vancouver", "Canada", "British Columbia", 49.2827, -123.1207, "America/Vancouver"),
        CityOption("Mexico City", "Mexico", "CDMX", 19.4326, -99.1332, "America/Mexico_City"),
        CityOption("São Paulo", "Brazil", "São Paulo", -23.5505, -46.6333, "America/Sao_Paulo"),
        CityOption("Buenos Aires", "Argentina", null, -34.6037, -58.3816, "America/Argentina/Buenos_Aires"),

        // Europe
        CityOption("London", "United Kingdom", "England", 51.5074, -0.1278, "Europe/London"),
        CityOption("Paris", "France", "Île-de-France", 48.8566, 2.3522, "Europe/Paris"),
        CityOption("Berlin", "Germany", null, 52.5200, 13.4050, "Europe/Berlin"),
        CityOption("Warsaw", "Poland", "Masovia", 52.2297, 21.0122, "Europe/Warsaw"),
        CityOption("Madrid", "Spain", null, 40.4168, -3.7038, "Europe/Madrid"),
        CityOption("Rome", "Italy", "Lazio", 41.9028, 12.4964, "Europe/Rome"),
        CityOption("Amsterdam", "Netherlands", "North Holland", 52.3676, 4.9041, "Europe/Amsterdam"),
        CityOption("Zurich", "Switzerland", null, 47.3769, 8.5417, "Europe/Zurich"),
        CityOption("Vienna", "Austria", null, 48.2082, 16.3738, "Europe/Vienna"),
        CityOption("Prague", "Czechia", null, 50.0755, 14.4378, "Europe/Prague"),
        CityOption("Stockholm", "Sweden", null, 59.3293, 18.0686, "Europe/Stockholm"),
        CityOption("Dublin", "Ireland", null, 53.3498, -6.2603, "Europe/Dublin"),
        CityOption("Lisbon", "Portugal", null, 38.7223, -9.1393, "Europe/Lisbon"),
        CityOption("Athens", "Greece", null, 37.9838, 23.7275, "Europe/Athens"),
        CityOption("Istanbul", "Türkiye", null, 41.0082, 28.9784, "Europe/Istanbul"),

        // Middle East & Africa
        CityOption("Dubai", "United Arab Emirates", null, 25.2048, 55.2708, "Asia/Dubai"),
        CityOption("Riyadh", "Saudi Arabia", null, 24.7136, 46.6753, "Asia/Riyadh"),
        CityOption("Cairo", "Egypt", null, 30.0444, 31.2357, "Africa/Cairo"),
        CityOption("Cape Town", "South Africa", "Western Cape", -33.9249, 18.4241, "Africa/Johannesburg"),
        CityOption("Lagos", "Nigeria", null, 6.5244, 3.3792, "Africa/Lagos"),

        // Asia & Oceania
        CityOption("Tokyo", "Japan", null, 35.6762, 139.6503, "Asia/Tokyo"),
        CityOption("Seoul", "South Korea", null, 37.5665, 126.9780, "Asia/Seoul"),
        CityOption("Singapore", "Singapore", null, 1.3521, 103.8198, "Asia/Singapore"),
        CityOption("Hong Kong", "China", null, 22.3193, 114.1694, "Asia/Hong_Kong"),
        CityOption("Shanghai", "China", null, 31.2304, 121.4737, "Asia/Shanghai"),
        CityOption("Taipei", "Taiwan", null, 25.0330, 121.5654, "Asia/Taipei"),
        CityOption("Bangkok", "Thailand", null, 13.7563, 100.5018, "Asia/Bangkok"),
        CityOption("Mumbai", "India", "Maharashtra", 19.0760, 72.8777, "Asia/Kolkata"),
        CityOption("Sydney", "Australia", "New South Wales", -33.8688, 151.2093, "Australia/Sydney"),
        CityOption("Auckland", "New Zealand", null, -36.8485, 174.7633, "Pacific/Auckland")
    )

    fun filterLocal(query: String): List<CityOption> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ALL
        return ALL.filter { city ->
            city.name.contains(trimmed, ignoreCase = true) ||
                city.country.contains(trimmed, ignoreCase = true) ||
                (city.region?.contains(trimmed, ignoreCase = true) == true)
        }
    }
}
