package com.example.evcarui.route

import com.example.evcarui.charging.GeoMath
import com.example.evcarui.charging.LatLng
import kotlin.math.cos
import kotlin.math.sqrt

/** Where a point lies relative to a route. */
data class Projection(
    /** Road distance from the start to the closest point of the route. */
    val alongKm: Double,
    /** Straight-line distance from the point to the route. */
    val offsetKm: Double
)

/**
 * Measures positions along a route. Distances along the drawn line are scaled to the
 * routing service's road distance, so "km 162" matches the trip's total distance.
 */
class RouteProjection(geometry: RouteGeometry) {

    private val points = geometry.points
    private val cumulativeKm: DoubleArray
    private val scale: Double

    init {
        require(points.size >= 2) { "A route needs at least two points" }
        cumulativeKm = DoubleArray(points.size)
        for (i in 1 until points.size) {
            cumulativeKm[i] = cumulativeKm[i - 1] + GeoMath.distanceKm(points[i - 1], points[i])
        }
        val drawn = cumulativeKm.last()
        scale = if (drawn > 0) geometry.distanceKm / drawn else 1.0
    }

    fun project(point: LatLng): Projection {
        // Flat-earth approximation around the point: accurate to metres over a few km
        val kmPerDegLat = 110.574
        val kmPerDegLng = 111.320 * cos(Math.toRadians(point.latitude))
        var best = Double.MAX_VALUE
        var bestAlong = 0.0

        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            val ax = (a.longitude - point.longitude) * kmPerDegLng
            val ay = (a.latitude - point.latitude) * kmPerDegLat
            val bx = (b.longitude - point.longitude) * kmPerDegLng
            val by = (b.latitude - point.latitude) * kmPerDegLat
            val dx = bx - ax
            val dy = by - ay
            val lengthSq = dx * dx + dy * dy
            val t = if (lengthSq == 0.0) 0.0 else (-(ax * dx + ay * dy) / lengthSq).coerceIn(0.0, 1.0)
            val px = ax + t * dx
            val py = ay + t * dy
            val distance = sqrt(px * px + py * py)
            if (distance < best) {
                best = distance
                bestAlong = cumulativeKm[i] + t * (cumulativeKm[i + 1] - cumulativeKm[i])
            }
        }
        return Projection(alongKm = bestAlong * scale, offsetKm = best)
    }
}
