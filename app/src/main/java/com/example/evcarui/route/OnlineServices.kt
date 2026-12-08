package com.example.evcarui.route

import com.example.evcarui.charging.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Free OpenStreetMap services used by the route planner (no API key):
 *  - OSRM (router.project-osrm.org) for road routes;
 *  - Nominatim (nominatim.openstreetmap.org) for place search;
 *  - Open-Meteo (api.open-meteo.com) for elevation and the weather forecast.
 *
 * Both are public demo servers with usage limits, so the app only calls them when the
 * user asks (no search-as-you-type) and falls back to offline data when they fail.
 */
object OnlineServices {

    /** Nominatim's usage policy asks apps to identify themselves. */
    const val USER_AGENT = "EVCarUI/1.0 (Android; university project)"
    private const val TIMEOUT_MILLIS = 10_000

    private const val OSRM_URL = "https://router.project-osrm.org/route/v1/driving/"
    private const val NOMINATIM_URL = "https://nominatim.openstreetmap.org/search"
    private const val ELEVATION_URL = "https://api.open-meteo.com/v1/elevation"
    private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
    private const val FORECAST_FIELDS = "temperature_2m,precipitation,wind_speed_10m,wind_direction_10m,weather_code"

    /** Road route between two points. Throws [IOException] if the service fails. */
    suspend fun route(from: LatLng, to: LatLng): RouteGeometry {
        val coordinates = String.format(
            Locale.US, "%.6f,%.6f;%.6f,%.6f", from.longitude, from.latitude, to.longitude, to.latitude
        )
        val body = get("$OSRM_URL$coordinates?overview=full&geometries=polyline")
        return parseOsrmRoute(body)
    }

    /** Places in Malaysia matching [query]. Throws [IOException] if the service fails. */
    suspend fun searchPlaces(query: String): List<Place> {
        val url = "$NOMINATIM_URL?format=jsonv2&countrycodes=my&limit=8&q=" +
            URLEncoder.encode(query.trim(), "UTF-8")
        return parseNominatim(get(url))
    }

    /** Ground elevation in metres at each sample (up to 100). Throws [IOException] if the service fails. */
    suspend fun elevations(samples: List<RouteSample>): List<Double> {
        val body = get("$ELEVATION_URL?${coordinates(samples)}")
        return parseElevations(body, samples.size)
    }

    /**
     * Hourly forecast at each sample for [days] days from today (Open-Meteo allows up to 16).
     * Throws [IOException] if the service fails.
     */
    suspend fun forecasts(samples: List<RouteSample>, days: Int): List<WeatherForecast> {
        val body = get(
            "$FORECAST_URL?${coordinates(samples)}&hourly=$FORECAST_FIELDS&timeformat=unixtime" +
                "&forecast_days=${days.coerceIn(1, 16)}"
        )
        return parseForecasts(body, samples.map { it.alongKm })
    }

    private fun coordinates(samples: List<RouteSample>): String =
        "latitude=" + samples.joinToString(",") { String.format(Locale.US, "%.5f", it.position.latitude) } +
            "&longitude=" + samples.joinToString(",") { String.format(Locale.US, "%.5f", it.position.longitude) }

    fun parseElevations(body: String, expected: Int): List<Double> {
        val array = JSONObject(body).getJSONArray("elevation")
        if (array.length() != expected) throw IOException("Open-Meteo: ${array.length()} elevations for $expected points")
        return (0 until array.length()).map { array.getDouble(it) }
    }

    /** One location gives an object, several give an array in the same order. */
    fun parseForecasts(body: String, alongKm: List<Double>): List<WeatherForecast> {
        val trimmed = body.trimStart()
        val items = if (trimmed.startsWith("[")) {
            val array = JSONArray(trimmed)
            (0 until array.length()).map { array.getJSONObject(it) }
        } else {
            listOf(JSONObject(trimmed))
        }
        if (items.size != alongKm.size) throw IOException("Open-Meteo: ${items.size} forecasts for ${alongKm.size} points")
        return items.mapIndexed { index, item ->
            val hourly = item.getJSONObject("hourly")
            val time = hourly.getJSONArray("time")
            val temperature = hourly.getJSONArray("temperature_2m")
            val rain = hourly.getJSONArray("precipitation")
            val wind = hourly.getJSONArray("wind_speed_10m")
            val direction = hourly.getJSONArray("wind_direction_10m")
            val code = hourly.getJSONArray("weather_code")
            val hours = (0 until time.length()).mapNotNull { h ->
                // Open-Meteo leaves gaps as null; skip those hours
                if (temperature.isNull(h)) return@mapNotNull null
                HourlyWeather(
                    epochSeconds = time.getLong(h),
                    temperatureC = temperature.getDouble(h),
                    precipitationMm = rain.optDouble(h, 0.0).takeUnless { it.isNaN() } ?: 0.0,
                    windKmh = wind.optDouble(h, 0.0).takeUnless { it.isNaN() } ?: 0.0,
                    windFromDegrees = direction.optDouble(h, 0.0).takeUnless { it.isNaN() } ?: 0.0,
                    code = code.optInt(h, 0)
                )
            }
            WeatherForecast(alongKm[index], hours)
        }
    }

    fun parseOsrmRoute(body: String): RouteGeometry {
        val json = JSONObject(body)
        if (json.optString("code") != "Ok") throw IOException("OSRM: ${json.optString("code")}")
        val route = json.getJSONArray("routes").getJSONObject(0)
        val points = Polyline.decode(route.getString("geometry"))
        if (points.size < 2) throw IOException("OSRM: empty route")
        return RouteGeometry(
            points = points,
            distanceKm = route.getDouble("distance") / 1000.0,
            durationMinutes = route.getDouble("duration") / 60.0,
            source = RouteSource.ONLINE
        )
    }

    fun parseNominatim(body: String): List<Place> {
        val array = JSONArray(body)
        return (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            val display = item.optString("display_name")
            val name = item.optString("name").ifBlank { display.substringBefore(",") }
            Place(
                name = name,
                // The rest of the address, without the repeated name and "Malaysia"
                detail = display.split(",").map { it.trim() }
                    .filter { it != name && it != "Malaysia" }
                    .take(3).joinToString(", "),
                latitude = item.getString("lat").toDouble(),
                longitude = item.getString("lon").toDouble()
            )
        }.distinctBy { it.name to it.detail }
    }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept-Language", "en")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
