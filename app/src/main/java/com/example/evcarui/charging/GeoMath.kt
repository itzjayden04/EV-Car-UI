package com.example.evcarui.charging

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A latitude/longitude pair in degrees. */
data class LatLng(val latitude: Double, val longitude: Double)

object GeoMath {

    /** Mean Earth radius (IUGG), in km. */
    private const val EARTH_RADIUS_KM = 6371.0088

    /**
     * Great-circle ("as the crow flies") distance using the haversine formula.
     * Accurate to about 0.5 % because the Earth is treated as a sphere, which is
     * more than enough for ranking nearby stations. Road distance is longer.
     */
    fun distanceKm(from: LatLng, to: LatLng): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}
