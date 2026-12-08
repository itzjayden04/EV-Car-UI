package com.example.evcarui.route

import com.example.evcarui.charging.LatLng
import com.example.evcarui.vehicle.VehicleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.ZoneId

/** Robolectric only because the recorded OSRM responses are parsed with org.json. */
@RunWith(RobolectricTestRunner::class)
class TripConditionsTest {

    private val tesla = VehicleCatalog.TESLA_MODEL_3
    private val zone = ZoneId.of("Asia/Kuala_Lumpur")
    private fun at(text: String): Long = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    /** Tuesday 3 am: no traffic anywhere. */
    private val quiet = at("2026-12-08T03:00")

    /** 100 km due north, well outside any city (Tapah → Ipoh area is avoided on purpose: it is a straight line). */
    private val north = RouteGeometry(
        points = listOf(LatLng(3.80, 101.30), LatLng(4.70, 101.30)),
        distanceKm = 100.0, durationMinutes = 70.0, source = RouteSource.ONLINE
    )
    private val samples = RouteSampler.forElevation(north)
    private val baseKwh = 100.0 * tesla.whPerKm / 1000.0
    private val massKg = tesla.massKg + 150.0

    private fun weather(temperature: Double = 28.0, rain: Double = 0.0, wind: Double = 0.0, from: Double = 0.0) =
        listOf(WeatherForecast(50.0, (0..48).map {
            HourlyWeather(quiet / 1000 + it * 3600L, temperature, rain, wind, from, 0)
        }))

    private fun profile(elevations: List<Double>? = null, forecast: List<WeatherForecast>? = null, departure: Long = quiet) =
        TripProfileBuilder.build(north, tesla, samples, elevations, forecast, departure)

    @Test
    fun sampler_spacesPointsEvenly_fromStartToEnd() {
        assertEquals(51, samples.size)
        assertEquals(0.0, samples.first().alongKm, 1e-9)
        assertEquals(100.0, samples.last().alongKm, 1e-9)
        samples.zipWithNext().forEach { (a, b) -> assertEquals(2.0, b.alongKm - a.alongKm, 1e-6) }
        assertEquals(4.70, samples.last().position.latitude, 1e-9)
        // Long trips are capped at the services' 100-point limit
        val long = north.copy(distanceKm = 600.0)
        assertEquals(RouteSampler.MAX_ELEVATION_SAMPLES, RouteSampler.forElevation(long).size)
        assertEquals(RouteSampler.MAX_WEATHER_SAMPLES, RouteSampler.forWeather(long).size)
    }

    @Test
    fun withoutConditions_matchesTheSimpleEstimate() {
        val p = profile()
        assertEquals(baseKwh, p.totalKwh, 1e-9)
        assertEquals(70.0, p.totalMinutes, 1e-9)
        assertEquals(baseKwh / 2, p.kwhAt(50.0), 1e-9)
        val flat = TripProfile.flat(north, tesla)
        assertEquals(flat.totalKwh, p.totalKwh, 1e-9)
        val s = p.summary!!
        assertFalse(s.hasElevation)
        assertFalse(s.hasWeather)
        assertEquals(0.0, s.trafficMinutes, 1e-9)
    }

    @Test
    fun climbing_costsPotentialEnergy_andDescendingRecoversSome() {
        val up = profile(elevations = samples.map { it.alongKm * 10.0 }) // 0 → 1000 m
        val climbKwh = massKg * 9.81 * 1000.0 / 3.6e6 / 0.9
        assertEquals(baseKwh + climbKwh, up.totalKwh, 0.01)
        assertEquals(1000.0, up.summary!!.climbMetres, 1e-6)
        assertEquals(1000.0, up.summary!!.highestMetres!!, 1e-6)

        val down = profile(elevations = samples.map { 1000.0 - it.alongKm * 10.0 })
        val regenKwh = massKg * 9.81 * 1000.0 / 3.6e6 * 0.6
        assertEquals(baseKwh - regenKwh, down.totalKwh, 0.01)
        assertTrue(down.summary!!.elevationKwh < 0)
    }

    @Test
    fun steepDescent_neverGivesMoreEnergyThanTheCarUses() {
        val cliff = profile(elevations = samples.map { 3000.0 - it.alongKm * 30.0 })
        assertTrue(cliff.totalKwh >= 0)
        var previous = 0.0
        for (km in 0..100) {
            val kwh = cliff.kwhAt(km.toDouble())
            assertTrue(kwh >= previous - 1e-9)
            previous = kwh
        }
    }

    @Test
    fun smoothing_removesSpikes_butKeepsRealHills() {
        // A 30 m zig-zag on every sample would add up to 750 m of climbing without smoothing
        val noisy = samples.mapIndexed { i, _ -> if (i % 2 == 0) 100.0 else 130.0 }
        assertTrue(profile(elevations = noisy).summary!!.climbMetres < 300.0)
        assertEquals(listOf(0.0, 10.0, 20.0, 30.0), TripProfileBuilder.smooth(listOf(0.0, 10.0, 20.0, 30.0)))
    }

    @Test
    fun rain_addsRollingResistance() {
        assertEquals(baseKwh * 1.08, profile(forecast = weather(rain = 1.0)).totalKwh, 1e-6)
        assertEquals(baseKwh * 1.15, profile(forecast = weather(rain = 6.0)).totalKwh, 1e-6)
        assertTrue(profile(forecast = weather(rain = 1.0)).summary!!.weather.single().isRaining)
    }

    @Test
    fun headwind_costsEnergy_tailwindSaves() {
        // Driving north: wind FROM the north (0°) is a headwind
        val head = profile(forecast = weather(wind = 30.0, from = 0.0))
        val tail = profile(forecast = weather(wind = 30.0, from = 180.0))
        val side = profile(forecast = weather(wind = 30.0, from = 90.0))
        assertTrue(head.totalKwh > baseKwh * 1.05)
        assertTrue(tail.totalKwh < baseKwh * 0.97)
        assertEquals(baseKwh, side.totalKwh, 0.05)
        assertEquals(21.0, head.summary!!.weather.single().headwindKmh, 0.1)
    }

    @Test
    fun heat_runsTheAirConditioner() {
        // 34 °C is 6 °C above the reference: 0.6 kW for 70 minutes
        assertEquals(baseKwh + 0.6 * 70.0 / 60.0, profile(forecast = weather(temperature = 34.0)).totalKwh, 1e-6)
        assertTrue(profile(forecast = weather(temperature = 24.0)).totalKwh < baseKwh)
    }

    @Test
    fun forecast_outsideItsHours_isNotUsed() {
        val forecast = weather(rain = 5.0)
        assertNull(forecast.single().at(quiet / 1000 + 60 * 3600L))
        val later = profile(forecast = forecast, departure = quiet + 3 * 24 * 3600_000L)
        assertFalse(later.summary!!.hasWeather)
        assertEquals(baseKwh, later.totalKwh, 1e-9)
    }

    @Test
    fun traffic_followsTypicalMalaysianPatterns() {
        val kl = LatLng(3.1390, 101.6869)
        val highway = LatLng(3.80, 101.30)
        assertEquals(1.9, TrafficModel.factor(kl, at("2026-12-08T08:00")), 1e-9) // Tuesday morning
        assertEquals(1.9, TrafficModel.factor(kl, at("2026-12-08T18:30")), 1e-9)
        assertEquals(1.0, TrafficModel.factor(kl, at("2026-12-08T03:00")), 1e-9)
        assertEquals(1.2, TrafficModel.factor(kl, at("2026-12-12T15:00")), 1e-9) // Saturday
        assertEquals(1.0, TrafficModel.factor(highway, at("2026-12-08T08:00")), 1e-9)
        assertEquals(1.2, TrafficModel.factor(highway, at("2026-12-11T18:00")), 1e-9) // Friday evening
        assertEquals(1.25, TrafficModel.factor(highway, at("2026-12-13T16:00")), 1e-9) // Sunday
    }

    @Test
    fun rushHour_departureFromKl_addsTime() {
        val penang = RouteFixtures.osrm("kl_penang")
        val s = RouteSampler.forElevation(penang)
        val rush = TripProfileBuilder.build(penang, tesla, s, null, null, at("2026-12-08T08:00"))
        val night = TripProfileBuilder.build(penang, tesla, s, null, null, at("2026-12-08T00:30")) // arrives before 6 am
        assertEquals(penang.durationMinutes, night.totalMinutes, 1e-6)
        assertTrue(rush.summary!!.trafficMinutes in 10.0..40.0)
        assertEquals("Kuala Lumpur", rush.summary!!.busiestArea)
        assertEquals(penang.durationMinutes + rush.summary!!.trafficMinutes, rush.totalMinutes, 1e-6)
    }

    @Test
    fun bearing_isClockwiseFromNorth() {
        assertEquals(0.0, TripProfileBuilder.bearing(LatLng(3.0, 101.0), LatLng(4.0, 101.0)), 1e-6)
        assertEquals(90.0, TripProfileBuilder.bearing(LatLng(0.0, 101.0), LatLng(0.0, 102.0)), 1e-6)
        assertEquals(180.0, TripProfileBuilder.bearing(LatLng(4.0, 101.0), LatLng(3.0, 101.0)), 1e-6)
    }
}
