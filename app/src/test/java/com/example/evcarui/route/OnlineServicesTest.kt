package com.example.evcarui.route

import com.example.evcarui.charging.GeoMath
import com.example.evcarui.charging.LatLng
import com.example.evcarui.vehicle.VehicleCatalog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

    @Test
    fun parsesOpenMeteoElevation() {
        val penang = RouteFixtures.osrm("kl_penang")
        val samples = RouteSampler.forElevation(penang)
        val heights = OnlineServices.parseElevations(RouteFixtures.text("elevation_kl_penang.json"), samples.size)
        assertEquals(RouteFixtures.elevations(), heights)
        // KL and George Town are near sea level; the PLUS highway stays under 400 m
        assertTrue(heights.first() < 100 && heights.last() < 50)
        assertTrue(heights.all { it in -5.0..400.0 })
    }

    @Test(expected = IOException::class)
    fun elevationCountMismatch_throws() {
        OnlineServices.parseElevations("""{"elevation":[1.0,2.0]}""", 3)
    }

    @Test
    fun parsesOpenMeteoForecast_forSeveralPoints() {
        val penang = RouteFixtures.osrm("kl_penang")
        val samples = RouteSampler.forWeather(penang)
        val forecasts = OnlineServices.parseForecasts(
            RouteFixtures.text("forecast_kl_penang.json"), samples.map { it.alongKm }
        )
        assertEquals(samples.size, forecasts.size)
        assertEquals(samples.map { it.alongKm }, forecasts.map { it.alongKm })
        forecasts.forEach { f ->
            assertEquals(72, f.hours.size)
            assertTrue(f.hours.all { it.temperatureC in 15.0..40.0 && it.precipitationMm >= 0 && it.windFromDegrees in 0.0..360.0 })
        }
        assertNotNull(forecasts.first().at(1796774400L))
    }

    @Test
    fun parsesOpenMeteoForecast_forOnePoint_withGaps() {
        val body = """{"hourly":{"time":[100,3700],"temperature_2m":[30.5,null],"precipitation":[1.2,null],
            "wind_speed_10m":[10,null],"wind_direction_10m":[90,null],"weather_code":[61,null]}}"""
        val forecast = OnlineServices.parseForecasts(body, listOf(0.0)).single()
        assertEquals(1, forecast.hours.size)
        assertEquals(HourlyWeather(100, 30.5, 1.2, 10.0, 90.0, 61), forecast.hours.single())
    }

    @Test
    fun profile_usesEachServiceThatAnswers_andFallsBackForTheOthers() = runBlocking {
        val penang = RouteFixtures.osrm("kl_penang")
        val tesla = VehicleCatalog.TESLA_MODEL_3
        val departure = 1796774400000L // Wednesday 9 Dec 2026, 08:00 in Malaysia
        val now = departure - 3600_000L
        val forecastBody = RouteFixtures.text("forecast_kl_penang.json")
        var requestedDays = 0

        val full = RouteRepository.profile(
            penang, tesla, departure, now,
            elevationService = { RouteFixtures.elevations() },
            weatherService = { samples, days ->
                requestedDays = days
                OnlineServices.parseForecasts(forecastBody, samples.map { it.alongKm })
            }
        )
        assertEquals(3, requestedDays) // today, tomorrow and a margin for a long drive
        val summary = full.summary!!
        assertTrue(summary.hasElevation && summary.hasWeather)
        assertTrue(summary.climbMetres in 100.0..800.0)
        assertEquals(RouteSampler.MAX_WEATHER_SAMPLES, summary.weather.size)
        assertEquals("Kuala Lumpur", summary.busiestArea)
        assertEquals(summary.totalKwh, full.totalKwh, 1e-6)

        val offline = RouteRepository.profile(
            penang, tesla, departure, now,
            elevationService = { throw IOException("no network") },
            weatherService = { _, _ -> throw IOException("no network") }
        )
        assertFalse(offline.summary!!.hasElevation)
        assertFalse(offline.summary!!.hasWeather)
        assertEquals(penang.distanceKm * tesla.whPerKm / 1000.0, offline.totalKwh, 1e-6)
        // Traffic needs no network, so rush hour still counts
        assertEquals(summary.trafficMinutes, offline.summary!!.trafficMinutes, 1e-9)
    }
}
