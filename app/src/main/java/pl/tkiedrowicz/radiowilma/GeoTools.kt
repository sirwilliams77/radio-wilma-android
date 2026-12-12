// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import java.util.Locale
import java.util.concurrent.Executor

object GeoTools {
    /** Two numbers from a text such as "52.2297, 21.0122" (the format Google Maps copies); null when it is not a pair. */
    fun parsePair(text: String): Pair<Double, Double>? {
        val parts = Regex("-?\\d+(?:[.,]\\d+)?").findAll(text).map { it.value.replace(',', '.').toDoubleOrNull() }.toList()
        if (parts.size != 2) return null
        val a = parts[0] ?: return null
        val b = parts[1] ?: return null
        return a to b
    }

    fun parseNumber(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

    fun valid(lat: Double, lon: Double): Boolean = lat in -90.0..90.0 && lon in -180.0..180.0

    fun coordsLabel(lat: Double, lon: Double): String = String.format(Locale.US, "%.3f, %.3f", lat, lon)

    /**
     * The approximate position of the phone, read once. Needs the location permission (the caller asks for it).
     * [onResult] gets null when the position cannot be found.
     */
    @SuppressLint("MissingPermission")
    fun locateOnce(context: Context, onResult: (Location?) -> Unit) {
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            // With the approximate-location permission only the network provider may be used.
            val providers = listOf(LocationManager.NETWORK_PROVIDER).filter { lm.isProviderEnabled(it) }
            if (providers.isEmpty()) {
                onResult(null)
                return
            }
            val last = providers.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
            if (last != null && System.currentTimeMillis() - last.time < 30 * 60 * 1000L) {
                onResult(last)
                return
            }
            val provider = providers.first()
            val executor: Executor = ContextCompat.getMainExecutor(context)
            LocationManagerCompat.getCurrentLocation(lm, provider, CancellationSignal(), executor) { loc -> onResult(loc ?: last) }
        } catch (e: Exception) {
            onResult(null)
        }
    }

    /** A place name for a position when the phone can tell it (Geocoder), otherwise null. Call on a background thread. */
    @Suppress("DEPRECATION")
    fun placeName(context: Context, lat: Double, lon: Double, language: String): String? {
        return try {
            if (!Geocoder.isPresent()) return null
            val list = Geocoder(context, Locale.forLanguageTag(language)).getFromLocation(lat, lon, 1)
            val a = list?.firstOrNull() ?: return null
            a.locality ?: a.subAdminArea ?: a.adminArea
        } catch (e: Exception) {
            null
        }
    }
}
