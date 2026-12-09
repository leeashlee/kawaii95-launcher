package app.kawaii95.launcher.widgets

import app.kawaii95.launcher.util.service
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kawaii95.launcher.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.json.JSONObject
import java.net.HttpURLConnection
import javax.net.ssl.HttpsURLConnection
import app.kawaii95.launcher.util.Tls
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Current weather, as last fetched. Temperature is always stored in °C. */
data class WeatherNow(val tempC: Double, val code: Int, val isDay: Boolean, val aqi: Int?, val fetchedAt: Long)

/**
 * weather.exe data from Open-Meteo (open-meteo.com): free, no account, no API key.
 * One of two network uses in the launcher (the other is update/UpdateChecker). Nothing is fetched while weather is off (Settings).
 *
 * The place is either a typed city (looked up once) or, with "my location", the phone's rough
 * position from Android's own location service (no Google Play Services), asked only when the
 * weather refreshes and rounded to about 1 km before it is sent.
 */
class WeatherRepo(private val context: Context, private val settings: Settings) {
    private val locations = context.service<LocationManager>()

    private val cache = context.getSharedPreferences("k95_weather", Context.MODE_PRIVATE)

    var now by mutableStateOf(readCache())
        private set
    /** A short note for the widget while fetching or after a failure, else null. */
    var status by mutableStateOf<String?>(null)
        private set

    val enabled get() = settings.weatherHere || (settings.weatherCity.isNotEmpty() && settings.weatherLat.isNotEmpty())

    /** What the widget shows as the place. */
    val placeLabel get() = if (settings.weatherHere) "my location" else settings.weatherCity

    val locationAllowed get() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    private val stale get() = now.let { it == null || System.currentTimeMillis() - it.fetchedAt > MAX_AGE_MS }

    /** Fetches if there is a city and the last result is older than 30 minutes (or [force]). */
    suspend fun refresh(force: Boolean = false) {
        if (!enabled || (!force && !stale)) return
        val lat: String
        val lon: String
        if (settings.weatherHere) {
            if (!locationAllowed) { status = "allow location"; return }
            status = "finding you…"
            val here = currentLocation() ?: run { status = "location is off"; return }
            // Two decimals ≈ 1 km: enough for weather, and the exact spot never leaves the phone.
            lat = String.format(Locale.US, "%.2f", here.latitude)
            lon = String.format(Locale.US, "%.2f", here.longitude)
        } else {
            lat = settings.weatherLat
            lon = settings.weatherLon
        }
        status = "updating…"
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val w = getJson(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,weather_code,is_day&timezone=auto",
                ).getJSONObject("current")
                // Air quality is a separate service; the widget still works without it.
                val aqi = runCatching {
                    getJson(
                        "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon" +
                            "&current=european_aqi",
                    ).getJSONObject("current").optInt("european_aqi", -1).takeIf { it >= 0 }
                }.getOrNull()
                WeatherNow(
                    tempC = w.getDouble("temperature_2m"),
                    code = w.getInt("weather_code"),
                    isDay = w.optInt("is_day", 1) == 1,
                    aqi = aqi,
                    fetchedAt = System.currentTimeMillis(),
                )
            }
        }
        result.onSuccess { now = it; writeCache(it); status = null }
            .onFailure { status = "offline" }
    }

    /**
     * Looks the city up (Open-Meteo geocoding) and saves it. Returns the name it found, or null.
     * An empty [name] turns the weather off.
     */
    suspend fun setCity(name: String): String? {
        val q = name.trim()
        if (q.isEmpty()) {
            settings.weatherHere = false
            settings.weatherCity = ""
            settings.weatherLat = ""
            settings.weatherLon = ""
            now = null
            cache.edit().clear().apply()
            return null
        }
        val hit = withContext(Dispatchers.IO) {
            runCatching {
                getJson(
                    "https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name=" +
                        URLEncoder.encode(q, "UTF-8"),
                ).optJSONArray("results")?.optJSONObject(0)
            }.getOrNull()
        } ?: return null
        settings.weatherHere = false
        settings.weatherCity = hit.getString("name")
        settings.weatherLat = hit.getDouble("latitude").toString()
        settings.weatherLon = hit.getDouble("longitude").toString()
        now = null
        refresh(force = true)
        return settings.weatherCity
    }

    /** Switches to "my location" (the caller asks for the permission if needed). */
    suspend fun useLocation() {
        settings.weatherHere = true
        now = null
        cache.edit().clear().apply()
        refresh(force = true)
    }

    /**
     * A recent rough position: the newest one Android already has (under an hour old), else a fresh
     * one from the network/fused provider (up to 20 s). Null when location is switched off.
     */
    @SuppressLint("MissingPermission") // checked by the caller (locationAllowed)
    private suspend fun currentLocation(): Location? {
        val providers = listOfNotNull(
            if (Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else null,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
            LocationManager.GPS_PROVIDER,
        ).filter { runCatching { locations.isProviderEnabled(it) }.getOrDefault(false) || it == LocationManager.PASSIVE_PROVIDER }
        val recent = providers.mapNotNull { runCatching { locations.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.takeIf { System.currentTimeMillis() - it.time < 60 * 60 * 1000L }
        if (recent != null) return recent
        val live = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER } ?: return null
        return withTimeoutOrNull(20_000) {
            suspendCancellableCoroutine { cont ->
                val cancel = CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                runCatching {
                    // The compat call works on every Android (the platform one needs 11).
                    LocationManagerCompat.getCurrentLocation(
                        locations, live, cancel, ContextCompat.getMainExecutor(context),
                    ) { cont.resume(it) }
                }.onFailure { cont.resume(null) }
            }
        }
    }

    private fun getJson(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        if (c is HttpsURLConnection) c.sslSocketFactory = Tls.socketFactory(context)
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "Kawaii95Launcher")
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }

    private fun readCache(): WeatherNow? {
        if (!cache.contains("t")) return null
        return WeatherNow(
            tempC = cache.getFloat("t", 0f).toDouble(),
            code = cache.getInt("code", 0),
            isDay = cache.getBoolean("day", true),
            aqi = cache.getInt("aqi", -1).takeIf { it >= 0 },
            fetchedAt = cache.getLong("at", 0),
        )
    }

    private fun writeCache(w: WeatherNow) {
        cache.edit()
            .putFloat("t", w.tempC.toFloat())
            .putInt("code", w.code)
            .putBoolean("day", w.isDay)
            .putInt("aqi", w.aqi ?: -1)
            .putLong("at", w.fetchedAt)
            .apply()
    }

    companion object {
        const val MAX_AGE_MS = 30 * 60 * 1000L
    }
}

/** WMO weather code (what Open-Meteo returns) → icon file name in assets/weather/<theme>/. */
fun weatherIcon(code: Int, isDay: Boolean): String = when (code) {
    0 -> if (isDay) "clear-day" else "clear-night"
    1, 2 -> if (isDay) "partly-day" else "partly-night"
    3 -> "cloudy"
    45, 48 -> "fog"
    51, 53, 55 -> "drizzle"
    56, 57, 66, 67 -> "sleet"
    61, 63, 80, 81 -> "rain"
    65, 82 -> "heavy-rain"
    71, 73, 75, 77, 85, 86 -> "snow"
    95 -> "thunder"
    96, 99 -> "hail"
    else -> "cloudy"
}

/** WMO weather code → a short word for the widget. */
fun weatherText(code: Int): String = when (code) {
    0 -> "Clear"
    1 -> "Mostly clear"
    2 -> "Partly cloudy"
    3 -> "Cloudy"
    45, 48 -> "Fog"
    51, 53, 55 -> "Drizzle"
    56, 57 -> "Icy drizzle"
    61, 80 -> "Light rain"
    63, 81 -> "Rain"
    65, 82 -> "Heavy rain"
    66, 67 -> "Icy rain"
    71, 85 -> "Light snow"
    73, 75, 86 -> "Snow"
    77 -> "Snow grains"
    95 -> "Thunder"
    96, 99 -> "Hail storm"
    else -> "—"
}

/** European AQI → words (0–20 good … 100+ extreme). */
fun airText(aqi: Int?): String = when {
    aqi == null -> "Air: —"
    aqi <= 20 -> "Air: good"
    aqi <= 40 -> "Air: fair"
    aqi <= 60 -> "Air: okay"
    aqi <= 80 -> "Air: poor"
    aqi <= 100 -> "Air: bad"
    else -> "Air: awful"
}

fun formatTemp(tempC: Double, fahrenheit: Boolean): String {
    val v = if (fahrenheit) tempC * 9 / 5 + 32 else tempC
    return String.format(Locale.US, "%d°", Math.round(v))
}
