package com.example.evcarui.route

import com.example.evcarui.charging.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RouteGeometryTest {

    private val penang = RouteFixtures.osrm("kl_penang")

    @Test
    fun restAreas_lieOnTheRealRoute_inOrder() {
        val projection = RouteProjection(penang)
        val restAreas = listOf(
            LatLng(3.32999, 101.5582), LatLng(3.66312, 101.5200), LatLng(4.17891, 101.2893),
            LatLng(4.71446, 100.9455), LatLng(4.98890, 100.6652), LatLng(5.35262, 100.4212)
        ).map { projection.project(it) }

        restAreas.forEach { assertTrue("offset ${it.offsetKm}", it.offsetKm < 0.5) }
        assertEquals(restAreas.sortedBy { it.alongKm }, restAreas)
        // The end of the route projects to its total road distance
        assertEquals(penang.distanceKm, projection.project(penang.points.last()).alongKm, 0.01)
    }

    @Test
    fun aPointOffTheRoute_reportsItsDistance() {
        // Genting Highlands is ~20 km east of the North–South Expressway near KL
        val genting = RouteProjection(penang).project(LatLng(3.4237, 101.7934))
        assertTrue(genting.offsetKm in 15.0..30.0)
    }

    @Test
    fun offlineNetwork_isCloseToRealRoadDistances() {
        val kl = LatLng(3.1343, 101.6866)
        for ((destination, fixture) in listOf(
            LatLng(5.4141, 100.3327) to "kl_penang",
            LatLng(1.4927, 103.7414) to "kl_jb",
            LatLng(3.8077, 103.3260) to "kl_kuantan"
        )) {
            val real = RouteFixtures.osrm(fixture)
            val estimate = HighwayNetwork.route(kl, destination)
            assertEquals(RouteSource.OFFLINE_ESTIMATE, estimate.source)
            assertEquals(fixture, real.distanceKm, estimate.distanceKm, real.distanceKm * 0.08)
            assertEquals(fixture, real.durationMinutes, estimate.durationMinutes, real.durationMinutes * 0.2)
        }
    }

    @Test
    fun offlineNetwork_shortTripsGoDirect() {
        val route = HighwayNetwork.route(LatLng(3.1343, 101.6866), LatLng(3.1593, 101.7133))
        assertEquals(2, route.points.size)
        assertTrue(route.distanceKm in 4.0..8.0)
    }
}
