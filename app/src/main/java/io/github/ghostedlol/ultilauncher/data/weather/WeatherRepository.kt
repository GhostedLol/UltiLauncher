package io.github.ghostedlol.ultilauncher.data.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class Weather(val temperature: Double, val code: Int, val high: Double?, val low: Double?, val unit: String) {
    val description: String get() = WeatherCodes.describe(code)
}

/** Open-Meteo forecast (free, no key) for the phone's last known coarse location. */
@Singleton
class WeatherRepository @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun current(): Weather? = withContext(Dispatchers.IO) {
        val location = lastLocation() ?: return@withContext null
        val fahrenheit = Locale.getDefault().country in setOf("US", "LR", "MM")
        runCatching {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f".format(Locale.ROOT, location.latitude, location.longitude) +
                    "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1" +
                    if (fahrenheit) "&temperature_unit=fahrenheit" else "",
            )
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                parse(connection.inputStream.bufferedReader().use { it.readText() }, if (fahrenheit) "°F" else "°C")
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    @Suppress("MissingPermission")
    private fun lastLocation(): Location? {
        if (!hasPermission()) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        return listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    companion object {
        fun parse(json: String, unit: String): Weather? {
            val root = JSONObject(json)
            val current = root.optJSONObject("current") ?: return null
            val daily = root.optJSONObject("daily")
            val temp = current.optDouble("temperature_2m", Double.NaN).takeUnless(Double::isNaN) ?: return null
            return Weather(
                temperature = temp,
                code = current.optInt("weather_code", -1),
                high = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeUnless(Double::isNaN),
                low = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeUnless(Double::isNaN),
                unit = unit,
            )
        }
    }
}

/** WMO weather interpretation codes, as Open-Meteo returns them. */
object WeatherCodes {
    fun describe(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        85, 86 -> "Snow showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "—"
    }
}
