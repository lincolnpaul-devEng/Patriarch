package com.campus.network.feature.map

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.campus.network.feature.map.domain.GeoCoordinate
import com.campus.network.feature.map.domain.GeoSpatialMath
import com.campus.network.feature.map.domain.SearchSuggestionItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.abs

sealed interface LocationSettingsStatus {
    data object Enabled : LocationSettingsStatus
    data class ResolutionRequired(val exception: ResolvableApiException) : LocationSettingsStatus
    data object Unavailable : LocationSettingsStatus
}

/**
 * Lifecycle-safe wrapper around FusedLocationProviderClient, LocationSettingsClient,
 * and API-level-aware Geocoder.
 * Supports balanced updates for map browsing, system location settings checks/prompts,
 * and high-accuracy 1s updates during active AR navigation.
 */
@Singleton
class LiveLocationClient @Inject constructor(
    @ApplicationContext context: Context
) {
    private val appContext = context.applicationContext
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)
    private val settingsClient = LocationServices.getSettingsClient(appContext)
    private val locationManager: LocationManager? =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return runCatching { LocationManagerCompat.isLocationEnabled(lm) }.getOrDefault(false)
    }

    fun observeLocationServiceEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isLocationEnabled())
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                trySend(isLocationEnabled())
            }
        }
        val filter = IntentFilter().apply {
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                addAction(LocationManager.MODE_CHANGED_ACTION)
            }
        }
        val registered = runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }.isSuccess
        awaitClose {
            if (registered) {
                runCatching { appContext.unregisterReceiver(receiver) }
            }
        }
    }.distinctUntilChanged()

    suspend fun checkLocationSettings(): LocationSettingsStatus {
        val balancedRequest = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 5_000L).build()
        val highRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L).build()
        val settingsRequest = LocationSettingsRequest.Builder()
            .addLocationRequest(balancedRequest)
            .addLocationRequest(highRequest)
            .setAlwaysShow(true)
            .build()

        return suspendCancellableCoroutine { cont ->
            try {
                settingsClient.checkLocationSettings(settingsRequest)
                    .addOnSuccessListener {
                        if (cont.isActive) cont.resume(LocationSettingsStatus.Enabled)
                    }
                    .addOnFailureListener { ex ->
                        if (!cont.isActive) return@addOnFailureListener
                        if (ex is ResolvableApiException) {
                            cont.resume(LocationSettingsStatus.ResolutionRequired(ex))
                        } else {
                            cont.resume(
                                if (isLocationEnabled()) LocationSettingsStatus.Enabled
                                else LocationSettingsStatus.Unavailable
                            )
                        }
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) {
                            cont.resume(
                                if (isLocationEnabled()) LocationSettingsStatus.Enabled
                                else LocationSettingsStatus.Unavailable
                            )
                        }
                    }
            } catch (_: Exception) {
                if (cont.isActive) {
                    cont.resume(
                        if (isLocationEnabled()) LocationSettingsStatus.Enabled
                        else LocationSettingsStatus.Unavailable
                    )
                }
            }
        }
    }

    /**
     * Returns only a real device coordinate previously persisted after an actual GPS/Network fix.
     * Returns null on a fresh device (never uses hardcoded/seeded coordinates).
     */
    fun getPersistedLastRealLocation(): GeoCoordinate? {
        return runCatching {
            if (!prefs.contains(KEY_LAST_LAT) || !prefs.contains(KEY_LAST_LNG)) {
                return null
            }
            val lat = Double.fromBits(prefs.getLong(KEY_LAST_LAT, 0L))
            val lng = Double.fromBits(prefs.getLong(KEY_LAST_LNG, 0L))
            if (isValidCoordinate(lat, lng)) GeoCoordinate(lat, lng) else null
        }.getOrNull()
    }

    private fun persistRealLocation(location: Location) {
        if (!isValidCoordinate(location.latitude, location.longitude)) return
        runCatching {
            prefs.edit()
                .putLong(KEY_LAST_LAT, location.latitude.toRawBits())
                .putLong(KEY_LAST_LNG, location.longitude.toRawBits())
                .putLong(KEY_LAST_SAVED_AT, System.currentTimeMillis())
                .apply()
        }
    }

    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(
        intervalMs: Long = 5_000L,
        minDistanceMeters: Float = 10f,
        highAccuracy: Boolean = false
    ): Flow<Location> = callbackFlow {
        val priority = if (highAccuracy) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val effectiveInterval = if (highAccuracy) intervalMs.coerceAtMost(1_500L) else intervalMs
        val effectiveDistance = if (highAccuracy) {
            minDistanceMeters.coerceAtMost(1.5f)
        } else {
            minDistanceMeters.coerceAtMost(5f)
        }

        val request = LocationRequest.Builder(priority, effectiveInterval)
            .setMinUpdateIntervalMillis((effectiveInterval / 2L).coerceAtLeast(500L))
            .setMinUpdateDistanceMeters(effectiveDistance)
            .setWaitForAccurateLocation(highAccuracy)
            .build()

        val initialToken = CancellationTokenSource()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                if (isValidCoordinate(loc.latitude, loc.longitude)) {
                    persistRealLocation(loc)
                    trySend(loc)
                }
            }
        }

        try {
            fusedClient.lastLocation.addOnSuccessListener { last ->
                if (last != null && isValidCoordinate(last.latitude, last.longitude)) {
                    persistRealLocation(last)
                    trySend(last)
                }
            }
            val initialPriority = if (highAccuracy) {
                Priority.PRIORITY_HIGH_ACCURACY
            } else {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            }
            fusedClient.getCurrentLocation(initialPriority, initialToken.token)
                .addOnSuccessListener { current ->
                    if (current != null && isValidCoordinate(current.latitude, current.longitude)) {
                        persistRealLocation(current)
                        trySend(current)
                    }
                }
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener {
                    // Non-fatal: system location service may be disabled or temporarily unavailable.
                }
        } catch (_: SecurityException) {
            close()
        } catch (_: Exception) {
            close()
        }

        awaitClose {
            initialToken.cancel()
            runCatching { fusedClient.removeLocationUpdates(callback) }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getLastOrCurrentLocation(): Location? {
        if (!isLocationEnabled()) return null
        val resolved = (
            requestCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY)
                ?: requestCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                ?: requestLastLocation()
                ?: getAndroidLastKnownLocation()
            )?.takeIf { isValidCoordinate(it.latitude, it.longitude) }
        if (resolved != null) {
            persistRealLocation(resolved)
        }
        return resolved
    }

    @SuppressLint("MissingPermission")
    private fun getAndroidLastKnownLocation(): Location? {
        val lm = locationManager ?: return null
        return runCatching {
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            ).mapNotNull { provider ->
                runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            }.filter { isValidCoordinate(it.latitude, it.longitude) }
                .maxByOrNull { it.time }
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestCurrentLocation(priority: Int): Location? =
        suspendCancellableCoroutine { cont ->
            try {
                val tokenSource = CancellationTokenSource()
                cont.invokeOnCancellation { tokenSource.cancel() }
                fusedClient.getCurrentLocation(priority, tokenSource.token)
                    .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    .addOnCanceledListener { if (cont.isActive) cont.resume(null) }
            } catch (_: SecurityException) {
                if (cont.isActive) cont.resume(null)
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }

    @SuppressLint("MissingPermission")
    private suspend fun requestLastLocation(): Location? =
        suspendCancellableCoroutine { cont ->
            try {
                fusedClient.lastLocation
                    .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    .addOnCanceledListener { if (cont.isActive) cont.resume(null) }
            } catch (_: SecurityException) {
                if (cont.isActive) cont.resume(null)
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }

    companion object {
        private const val PREFS_NAME = "campus_live_location_cache"
        private const val KEY_LAST_LAT = "last_real_lat"
        private const val KEY_LAST_LNG = "last_real_lng"
        private const val KEY_LAST_SAVED_AT = "last_real_saved_at"

        fun isValidCoordinate(latitude: Double, longitude: Double): Boolean {
            return latitude.isFinite() &&
                longitude.isFinite() &&
                latitude in -90.0..90.0 &&
                longitude in -180.0..180.0 &&
                (abs(latitude) > 1e-6 || abs(longitude) > 1e-6)
        }
    }

    suspend fun reverseGeocode(latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocation(
                        latitude,
                        longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(formatAddress(addresses.firstOrNull()))
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    )
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    @Suppress("DEPRECATION")
                    val list = geocoder.getFromLocation(latitude, longitude, 1)
                    formatAddress(list?.firstOrNull())
                }.getOrNull()
            }
        }
    }

    private fun formatAddress(addr: Address?): String? {
        if (addr == null) return null
        val parts = listOfNotNull(
            addr.featureName,
            addr.thoroughfare,
            addr.subLocality,
            addr.locality
        )
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        return if (parts.isNotEmpty()) {
            parts.joinToString(", ")
        } else {
            addr.getAddressLine(0)?.takeIf { it.isNotBlank() }
        }
    }

    /**
     * Forward geocoding search powered by Android's Google Play Services Geocoder.
     * Resolves real-world places, streets, landmarks, businesses, and cities worldwide.
     */
    suspend fun searchLocations(
        query: String,
        proximity: GeoCoordinate? = null,
        maxResults: Int = 8
    ): List<SearchSuggestionItem> {
        val trimmed = query.trim()
        if (trimmed.length < 2 || !Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(appContext, Locale.getDefault())

        // Try proximity-biased bounding box (~0.45 deg ~ 50 km) first if user GPS is available, then global fallback.
        val localAddresses = if (proximity != null) {
            queryGeocoderAddresses(
                geocoder = geocoder,
                query = trimmed,
                maxResults = maxResults,
                lowerLeftLat = (proximity.latitude - 0.45).coerceIn(-89.9, 89.9),
                lowerLeftLng = (proximity.longitude - 0.45).coerceIn(-179.9, 179.9),
                upperRightLat = (proximity.latitude + 0.45).coerceIn(-89.9, 89.9),
                upperRightLng = (proximity.longitude + 0.45).coerceIn(-179.9, 179.9)
            )
        } else {
            emptyList()
        }

        val globalAddresses = if (localAddresses.size < 3) {
            queryGeocoderAddresses(geocoder = geocoder, query = trimmed, maxResults = maxResults)
        } else {
            emptyList()
        }

        return (localAddresses + globalAddresses)
            .filter { it.hasLatitude() && it.hasLongitude() }
            .distinctBy { "${"%.5f".format(Locale.US, it.latitude)}:${"%.5f".format(Locale.US, it.longitude)}" }
            .take(maxResults)
            .mapIndexed { idx, addr ->
                val coord = GeoCoordinate(addr.latitude, addr.longitude)
                val fullLine = addr.getAddressLine(0)?.trim().orEmpty()
                val primaryName = addr.featureName?.trim()
                    ?.takeIf { it.isNotBlank() && !it.all { ch -> ch.isDigit() } }
                    ?: addr.thoroughfare?.trim()?.takeIf { it.isNotBlank() }
                    ?: addr.subLocality?.trim()?.takeIf { it.isNotBlank() }
                    ?: addr.locality?.trim()?.takeIf { it.isNotBlank() }
                    ?: fullLine.substringBefore(",").trim().ifBlank { trimmed }
                val subtitleParts = listOfNotNull(
                    addr.thoroughfare,
                    addr.subLocality,
                    addr.locality,
                    addr.adminArea,
                    addr.countryName
                )
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.equals(primaryName, ignoreCase = true) }
                    .distinct()
                val subtitle = if (subtitleParts.isNotEmpty()) {
                    subtitleParts.joinToString(", ")
                } else {
                    fullLine.ifBlank { formatAddress(addr) ?: "Google Location" }
                }

                SearchSuggestionItem(
                    id = "geo_${idx}_${"%.5f".format(Locale.US, addr.latitude)}_${"%.5f".format(Locale.US, addr.longitude)}",
                    name = primaryName,
                    subtitle = subtitle,
                    distanceMeters = proximity?.let { GeoSpatialMath.haversineMeters(it, coord) },
                    coordinate = coord,
                    isCampusPlace = false
                )
            }
    }

    private suspend fun queryGeocoderAddresses(
        geocoder: Geocoder,
        query: String,
        maxResults: Int,
        lowerLeftLat: Double? = null,
        lowerLeftLng: Double? = null,
        upperRightLat: Double? = null,
        upperRightLng: Double? = null
    ): List<Address> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    val listener = object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (cont.isActive) cont.resume(addresses.toList())
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                    }
                    if (lowerLeftLat != null && lowerLeftLng != null && upperRightLat != null && upperRightLng != null) {
                        geocoder.getFromLocationName(
                            query,
                            maxResults,
                            lowerLeftLat,
                            lowerLeftLng,
                            upperRightLat,
                            upperRightLng,
                            listener
                        )
                    } else {
                        geocoder.getFromLocationName(query, maxResults, listener)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(emptyList())
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    @Suppress("DEPRECATION")
                    if (lowerLeftLat != null && lowerLeftLng != null && upperRightLat != null && upperRightLng != null) {
                        geocoder.getFromLocationName(
                            query,
                            maxResults,
                            lowerLeftLat,
                            lowerLeftLng,
                            upperRightLat,
                            upperRightLng
                        ).orEmpty()
                    } else {
                        geocoder.getFromLocationName(query, maxResults).orEmpty()
                    }
                }.getOrDefault(emptyList())
            }
        }
    }
}
