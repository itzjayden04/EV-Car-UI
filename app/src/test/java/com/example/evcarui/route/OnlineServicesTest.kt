package com.example.evcarui.route

import com.example.evcarui.charging.GeoMath
import com.example.evcarui.charging.LatLng
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

/** Parsing real responses (org.json needs Robolectric's Android classes). */
@RunWith(RobolectricTestRunner::class)
class OnlineServicesTest {

    @Test
    fun parsesOsrmRoute_KlToPenang() {
        val route = RouteFixtures.osrm("kl_penang")
        assertEquals(RouteSource.ONLINE, route.source)
        assertEquals(352.1, route.distanceKm, 0.1)
        assertEquals(258.6, route.durationMinutes, 0.1)
        assertEquals(4538, route.points.size)
        assertTrue(GeoMath.distanceKm(route.points.first(), LatLng(3.1343, 101.6866)) < 1)
        assertTrue(GeoMath.distanceKm(route.points.last(), LatLng(5.4141, 100.3327)) < 1)
    }

    @Test(expected = IOException::class)
    fun osrmError_throws() {
        OnlineServices.parseOsrmRoute("""{"code":"NoRoute","message":"Impossible route"}""")
    }

    @Test
    fun parsesNominatimResults() {
        val ipoh = OnlineServices.parseNominatim(RouteFixtures.text("nominatim_ipoh.json")).single()
        assertEquals("Majlis Bandaraya Ipoh", ipoh.name)
        assertEquals("Kinta, Perak", ipoh.detail)
        assertEquals(4.5987, ipoh.latitude, 1e-3)

        val midValley = OnlineServices.parseNominatim(RouteFixtures.text("nominatim_mid_valley.json"))
        assertTrue(midValley.size >= 2)
        assertTrue(midValley.all { it.detail.isNotBlank() && !it.detail.contains("Malaysia") })
        assertEquals(emptyList<Place>(), OnlineServices.parseNominatim("[]"))
    }

    @Test
    fun repository_fallsBackToOfflineEstimate_whenTheServiceFails() = runBlocking {
        val route = RouteRepository.route(LatLng(3.1343, 101.6866), LatLng(5.4141, 100.3327)) { _, _ ->
            throw IOException("no network")
        }
        assertEquals(RouteSource.OFFLINE_ESTIMATE, route.source)
        val online = RouteRepository.route(LatLng(3.1343, 101.6866), LatLng(5.4141, 100.3327)) { _, _ ->
            RouteFixtures.osrm("kl_penang")
        }
        assertEquals(RouteSource.ONLINE, online.source)
    }
}
