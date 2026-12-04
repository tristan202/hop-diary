package dk.hopdiary.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Phone location and address lookups with the platform's LocationManager and Geocoder (no extra libraries). */
object Places {
    /** Caller must hold a location permission. null when the phone can't get a fix within 15 s. */
    @SuppressLint("MissingPermission")
    suspend fun current(ctx: Context): Location? {
        val lm = ctx.getSystemService(LocationManager::class.java)
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter { lm.isProviderEnabled(it) }
        val last = providers.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || providers.isEmpty()) return last
        return withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine { cont ->
                val cancel = android.os.CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                lm.getCurrentLocation(providers.first(), cancel, ctx.mainExecutor) { cont.resume(it) }
            }
        } ?: last
    }

    /** "Mikkeller Bar, København" style name for a point, or null. */
    @Suppress("DEPRECATION") // the async Geocoder API is API 33+
    suspend fun describe(ctx: Context, lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val a = runCatching { Geocoder(ctx).getFromLocation(lat, lng, 1) }.getOrNull()?.firstOrNull() ?: return@withContext null
        val street = listOfNotNull(a.thoroughfare, a.subThoroughfare).joinToString(" ").ifBlank { null }
        listOfNotNull(a.featureName?.takeUnless { it == a.subThoroughfare || it == street }, street, a.locality)
            .distinct().joinToString(", ").ifBlank { null }
    }

    /** Coordinates for a place name such as "Mikkeller Bar, Danmark", or null when not found. */
    @Suppress("DEPRECATION")
    suspend fun find(ctx: Context, query: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching { Geocoder(ctx).getFromLocationName(query, 1) }.getOrNull()?.firstOrNull()?.let { it.latitude to it.longitude }
    }
}
