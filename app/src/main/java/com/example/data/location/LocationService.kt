package com.example.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DetectedLocation
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

private val Context.locationDataStore by preferencesDataStore(name = "nearbest_location_prefs")

sealed interface LocationResult {
    data class Success(val location: DetectedLocation) : LocationResult
    data class Error(val reason: String) : LocationResult
}

/**
 * Privacy-first GPS location & Nominatim reverse geocoding service.
 * Only requests location when the user explicitly taps "Use My Location".
 * Keeps location in session memory unless the user opts in to save it.
 */
class LocationService(private val context: Context) {

    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private object Keys {
        val SAVED_JSON = stringPreferencesKey("saved_location_json")
    }

    @SuppressLint("MissingPermission")
    suspend fun detectAndReverseGeocode(languageCode: String): LocationResult {
        val coordinates = fetchFreshCoordinates()
            ?: return LocationResult.Error("location_unavailable")

        return reverseGeocode(
            lat = coordinates.latitude,
            lon = coordinates.longitude,
            languageCode = languageCode
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFreshCoordinates(): Location? =
        suspendCancellableCoroutine { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }

            fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        cont.resume(loc)
                    } else {
                        fusedClient.lastLocation
                            .addOnSuccessListener { last -> cont.resume(last) }
                            .addOnFailureListener { cont.resume(null) }
                    }
                }
                .addOnFailureListener {
                    fusedClient.lastLocation
                        .addOnSuccessListener { last -> cont.resume(last) }
                        .addOnFailureListener { cont.resume(null) }
                }
        }

    suspend fun reverseGeocode(lat: Double, lon: Double, languageCode: String): LocationResult =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lon&zoom=14&addressdetails=1"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "NearbestAndroidApp/1.0")
                    .header("Accept-Language", languageCode)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext LocationResult.Error("location_unavailable")
                    }
                    val body = response.body?.string() ?: return@withContext LocationResult.Error("location_unavailable")
                    val root = JSONObject(body)
                    val addr = root.optJSONObject("address") ?: JSONObject()

                    val village = addr.optString("village")
                        .ifBlank { addr.optString("hamlet") }
                        .ifBlank { addr.optString("neighbourhood") }
                    val city = addr.optString("city")
                        .ifBlank { addr.optString("town") }
                        .ifBlank { addr.optString("municipality") }
                    val district = addr.optString("county")
                        .ifBlank { addr.optString("state_district") }
                        .ifBlank { addr.optString("suburb") }
                    val governorate = addr.optString("state")
                        .ifBlank { addr.optString("region") }
                    val country = addr.optString("country")
                    val countryCode = addr.optString("country_code", "EG").uppercase()

                    LocationResult.Success(
                        DetectedLocation(
                            village = village,
                            city = city,
                            district = district,
                            governorate = governorate,
                            country = country,
                            countryCode = countryCode,
                            latitude = lat,
                            longitude = lon,
                            savedForFutureSessions = false
                        )
                    )
                }
            } catch (_: Exception) {
                LocationResult.Error("location_unavailable")
            }
        }

    suspend fun loadSavedLocation(): DetectedLocation? {
        return try {
            val prefs = context.locationDataStore.data.first()
            val raw = prefs[Keys.SAVED_JSON] ?: return null
            val json = JSONObject(raw)
            DetectedLocation(
                village = json.optString("village"),
                city = json.optString("city"),
                district = json.optString("district"),
                governorate = json.optString("governorate"),
                country = json.optString("country"),
                countryCode = json.optString("countryCode", "EG"),
                savedForFutureSessions = true
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveLocationForFutureSessions(location: DetectedLocation) {
        val json = JSONObject().apply {
            put("village", location.village)
            put("city", location.city)
            put("district", location.district)
            put("governorate", location.governorate)
            put("country", location.country)
            put("countryCode", location.countryCode)
        }.toString()
        context.locationDataStore.edit { prefs ->
            prefs[Keys.SAVED_JSON] = json
        }
    }

    suspend fun clearSavedLocation() {
        context.locationDataStore.edit { prefs ->
            prefs.remove(Keys.SAVED_JSON)
        }
    }

    companion object {
        // Manual fallback directory when GPS is denied or unavailable
        val EGYPT_GOVERNORATES = mapOf(
            "الشرقية" to listOf("فاقوس", "الزقازيق", "العاشر من رمضان", "بلبيس", "منيا القمح", "أبو حماد"),
            "القاهرة" to listOf("مدينة نصر", "المعادي", "مصر الجديدة", "التجمع الخامس", "وسط البلد"),
            "الجيزة" to listOf("الدقي", "المهندسين", "6 أكتوبر", "الشيخ زايد", "الهرم"),
            "الإسكندرية" to listOf("سموحة", "سيدي جابر", "المنتزه", "محطة الرمل"),
            "الدقهلية" to listOf("المنصورة", "طلخا", "ميت غمر", "السنبلاوين")
        )

        val US_STATES = mapOf(
            "California" to listOf("San Francisco", "Los Angeles", "San Diego", "San Jose"),
            "New York" to listOf("New York City", "Buffalo", "Rochester"),
            "Texas" to listOf("Austin", "Houston", "Dallas")
        )
    }
}
