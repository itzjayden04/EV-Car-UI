package com.example.evcarui.charging

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoMathTest {

    @Test
    fun samePoint_isZero() {
        val p = LatLng(3.1343, 101.6866)
        assertEquals(0.0, GeoMath.distanceKm(p, p), 1e-9)
    }

    @Test
    fun oneDegreeOfLatitude_isAbout111Km() {
        // 2 * pi * 6371.0088 / 360 = 111.195 km
        assertEquals(111.195, GeoMath.distanceKm(LatLng(0.0, 0.0), LatLng(1.0, 0.0)), 0.001)
    }

    @Test
    fun isSymmetric() {
        val a = LatLng(3.1343, 101.6866)
        val b = LatLng(2.9264, 101.6964)
        assertEquals(GeoMath.distanceKm(a, b), GeoMath.distanceKm(b, a), 1e-9)
    }

    @Test
    fun klSentralToPutrajaya_isAbout23Km() {
        // Straight-line distance; the road trip is longer
        val d = GeoMath.distanceKm(LatLng(3.1343, 101.6866), LatLng(2.9264, 101.6964))
        assertEquals(23.1, d, 0.3)
    }
}
