package com.dualcity.btcwidget.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

data class ResolvedLocation(
    val latitude: Double,
    val longitude: Double,
    val cityName: String
)

object LocationResolver {

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    @SuppressLint("MissingPermission")
    suspend fun resolveCurrentLocation(
        context: Context,
        requestFreshFix: Boolean = true,
        maxLocationAgeMs: Long = 30 * 60 * 1000L
    ): ResolvedLocation? = withContext(Dispatchers.IO) {
        if (!hasLocationPermission(context)) return@withContext null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext null

        val lastKnown = findBestLastKnownLocation(manager)
        val staleThreshold = System.currentTimeMillis() - maxLocationAgeMs.coerceAtLeast(0L)

        val location = if (requestFreshFix && (lastKnown == null || lastKnown.time < staleThreshold)) {
            requestSingleLocationFix(context, manager) ?: lastKnown
        } else {
            lastKnown ?: if (requestFreshFix) requestSingleLocationFix(context, manager) else null
        } ?: return@withContext null

        val cityName = reverseGeocodeCity(context, location.latitude, location.longitude)
            ?: fallbackCityFromTimezone()

        ResolvedLocation(
            latitude = location.latitude,
            longitude = location.longitude,
            cityName = cityName
        )
    }

    @SuppressLint("MissingPermission")
    private fun findBestLastKnownLocation(manager: LocationManager): Location? {
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        var best: Location? = null
        for (provider in providers) {
            val loc = runCatching {
                if (manager.allProviders.contains(provider)) {
                    manager.getLastKnownLocation(provider)
                } else {
                    null
                }
            }.getOrNull() ?: continue

            if (best == null || loc.time > best.time) {
                best = loc
            }
        }
        return best
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocationFix(
        context: Context,
        manager: LocationManager
    ): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null

        val preferredProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }.filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }

        val provider = preferredProviders.firstOrNull() ?: return null

        return withTimeoutOrNull(5_000L) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    manager.getCurrentLocation(
                        provider,
                        signal,
                        context.mainExecutor
                    ) { location ->
                        if (cont.isActive) {
                            cont.resume(location)
                        }
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private suspend fun reverseGeocodeCity(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(4_000L) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                            if (cont.isActive) {
                                cont.resume(extractCityName(addresses.firstOrNull()))
                            }
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                extractCityName(addresses?.firstOrNull())
            }.getOrNull()
        }
    }

    private fun extractCityName(address: Address?): String? {
        if (address == null) return null
        return listOf(
            address.locality,
            address.subAdminArea,
            address.adminArea,
            address.featureName
        ).firstOrNull { !it.isNullOrBlank() }
    }

    fun fallbackCityFromTimezone(timezoneId: String = TimeZone.getDefault().id): String {
        val segment = timezoneId.substringAfterLast('/', timezoneId)
        return segment.replace('_', ' ').ifBlank { "Current Location" }
    }
}
