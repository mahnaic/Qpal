package com.example.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.DistanceUnit
import com.example.data.model.GeoLocationPoint
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "LocationGeocodingMgr"
private const val EARTH_RADIUS_KM = 6371.0088

class LocationGeocodingManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(appContext) }
    private val userAgent: String = "${appContext.packageName}/1.0 (Qpal)"

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /**
     * Configures OSMDroid to store tile caches strictly inside app-private cacheDir
     * (zero external storage permissions) with a compliant User-Agent header.
     */
    fun configureOsmdroid() {
        val baseDir = File(appContext.cacheDir, "osmdroid").apply { mkdirs() }
        val tileDir = File(baseDir, "tiles").apply { mkdirs() }
        val config = Configuration.getInstance()
        config.userAgentValue = userAgent
        config.osmdroidBasePath = baseDir
        config.osmdroidTileCache = tileDir
    }

    /**
     * Fetches the device's real GPS location using FusedLocationProviderClient and reverse-geocodes
     * a readable street address when available.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): Result<GeoLocationPoint> {
        if (!hasLocationPermission()) {
            return Result.failure(SecurityException("Location permission is required to find your GPS position."))
        }
        return try {
            val tokenSource = CancellationTokenSource()
            val freshLocation = withTimeoutOrNull(8_000L) {
                try {
                    fusedClient.getCurrentLocation(
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                        tokenSource.token,
                    ).await()
                } finally {
                    tokenSource.cancel()
                }
            }
            val location = freshLocation ?: fusedClient.lastLocation.await()
            if (location == null) {
                return Result.failure(IllegalStateException("Could not get a GPS fix. Make sure Location is turned on."))
            }
            val addressText = reverseGeocode(location.latitude, location.longitude)
            Result.success(
                GeoLocationPoint(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    label = addressText.ifBlank { "My Location" },
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching current location", e)
            Result.failure(e)
        }
    }

    /**
     * Forward-geocodes a user-entered street address or city name into WGS84 coordinates.
     * Uses Android's built-in Geocoder first, with an OpenStreetMap Nominatim HTTPS fallback.
     */
    suspend fun geocodeAddress(rawQuery: String): GeoLocationPoint? = withContext(Dispatchers.IO) {
        val query = rawQuery.trim().take(240)
        if (query.length < 2) return@withContext null

        val platformResult = geocodeViaAndroidGeocoder(query)
        if (platformResult != null) return@withContext platformResult

        geocodeViaNominatim(query)
    }

    /**
     * Reverse-geocodes coordinates into a clean human-readable address line.
     */
    suspend fun reverseGeocode(latitude: Double, longitude: Double): String = withContext(Dispatchers.IO) {
        val platformAddress = reverseViaAndroidGeocoder(latitude, longitude)
        if (platformAddress.isNotBlank()) return@withContext platformAddress.take(240)

        reverseViaNominatim(latitude, longitude).take(240)
    }

    @Suppress("DEPRECATION")
    private suspend fun geocodeViaAndroidGeocoder(query: String): GeoLocationPoint? {
        if (!Geocoder.isPresent()) return null
        return try {
            val geocoder = Geocoder(appContext, Locale.getDefault())
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(5_000L) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocationName(query, 1) { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                    }
                }.orEmpty()
            } else {
                geocoder.getFromLocationName(query, 1).orEmpty()
            }
            val first = addresses.firstOrNull() ?: return null
            if (!first.hasLatitude() || !first.hasLongitude()) return null
            GeoLocationPoint(
                latitude = first.latitude,
                longitude = first.longitude,
                label = formatAndroidAddress(first).ifBlank { query },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Android Geocoder forward lookup failed, trying Nominatim", e)
            null
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseViaAndroidGeocoder(latitude: Double, longitude: Double): String {
        if (!Geocoder.isPresent()) return ""
        return try {
            val geocoder = Geocoder(appContext, Locale.getDefault())
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(5_000L) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(latitude, longitude, 1) { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                    }
                }.orEmpty()
            } else {
                geocoder.getFromLocation(latitude, longitude, 1).orEmpty()
            }
            addresses.firstOrNull()?.let { formatAndroidAddress(it) }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Android Geocoder reverse lookup failed, trying Nominatim", e)
            ""
        }
    }

    private fun formatAndroidAddress(address: Address): String {
        val fullLine = address.getAddressLine(0)?.trim().orEmpty()
        if (fullLine.isNotBlank()) return fullLine.take(240)
        return listOfNotNull(
            address.thoroughfare,
            address.subLocality,
            address.locality,
            address.adminArea,
            address.postalCode,
        ).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(", ").take(240)
    }

    private fun geocodeViaNominatim(query: String): GeoLocationPoint? {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://nominatim.openstreetmap.org/search?format=json&limit=1&q=$encoded")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                if (arr.length() == 0) return null
                val obj = arr.getJSONObject(0)
                val lat = obj.optString("lat").toDoubleOrNull() ?: return null
                val lon = obj.optString("lon").toDoubleOrNull() ?: return null
                val displayName = obj.optString("display_name", query).trim().take(240)
                GeoLocationPoint(latitude = lat, longitude = lon, label = displayName.ifBlank { query })
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Nominatim forward geocoding failed for '$query'", e)
            null
        }
    }

    private fun reverseViaNominatim(latitude: Double, longitude: Double): String {
        return try {
            val url = URL(
                String.format(
                    Locale.US,
                    "https://nominatim.openstreetmap.org/reverse?format=json&lat=%.6f&lon=%.6f",
                    latitude,
                    longitude,
                )
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return ""
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val obj = JSONObject(body)
                obj.optString("display_name", "").trim().take(240)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Nominatim reverse geocoding failed", e)
            ""
        }
    }

    /**
     * Launches native Google Maps turn-by-turn navigation if installed, falling back to generic
     * geo: intent or Google Maps web directions URL so navigation always works without permissions.
     */
    fun buildDirectionsIntent(latitude: Double, longitude: Double, label: String): Intent {
        val navUri = Uri.parse(
            String.format(Locale.US, "google.navigation:q=%.6f,%.6f", latitude, longitude)
        )
        val googleMapsIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        if (googleMapsIntent.resolveActivity(appContext.packageManager) != null) {
            return googleMapsIntent
        }

        val encodedLabel = Uri.encode(label.ifBlank { "Prospect" })
        val geoUri = Uri.parse(
            String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(%s)", latitude, longitude, latitude, longitude, encodedLabel)
        )
        val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)
        if (geoIntent.resolveActivity(appContext.packageManager) != null) {
            return geoIntent
        }

        val webUri = Uri.parse(
            String.format(Locale.US, "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f", latitude, longitude)
        )
        return Intent(Intent.ACTION_VIEW, webUri)
    }

    companion object {
        fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return EARTH_RADIUS_KM * c
        }

        fun formatDistance(distanceKm: Double, unit: DistanceUnit): String {
            val value = distanceKm / unit.kmPerUnit
            return when {
                value < 10.0 -> String.format(Locale.US, "%.1f %s", value, unit.shortUnit)
                else -> String.format(Locale.US, "%.1f %s", value, unit.shortUnit)
            }
        }
    }
}
