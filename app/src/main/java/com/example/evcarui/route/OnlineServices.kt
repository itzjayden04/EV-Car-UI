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
 *  - Nominatim (nominatim.openstreetmap.org) for place search.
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
