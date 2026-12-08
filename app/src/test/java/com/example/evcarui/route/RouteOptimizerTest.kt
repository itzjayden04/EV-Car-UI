package com.example.evcarui.route

import com.example.evcarui.charging.isDc
import com.example.evcarui.vehicle.VehicleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Robolectric only because the recorded OSRM responses are parsed with org.json. */
@RunWith(RobolectricTestRunner::class)
class RouteOptimizerTest {

    private val stations = RouteFixtures.stations()
    private val routes = listOf("kl_penang", "kl_jb", "kl_kuantan").map { RouteFixtures.osrm(it) }

    private fun assertSafe(plan: RoutePlan, options: PlanOptions) {
        assertNull(plan.problem)
        assertTrue(plan.arrivalPercent >= options.reservePercent - 1e-6)
        plan.stops.forEach {
            assertTrue(it.stationName, it.arrivePercent >= options.reservePercent - 1e-6)
            assertTrue(it.stationName, it.departPercent <= options.maxChargePercent + 1e-6)
            assertTrue(it.stationName, it.departPercent > it.arrivePercent)
        }
        assertEquals(plan.stops.sortedBy { it.alongKm }, plan.stops)
    }

    @Test
    fun fastest_isNeverSlowerThanTheGreedyPlan() {
        var compared = 0
        for (route in routes) for (vehicle in VehicleCatalog.all) for (start in listOf(40.0, 60.0, 90.0)) {
            val options = PlanOptions(startPercent = start)
            val greedy = RoutePlanner.planGreedy(route, vehicle, options, stations)
            if (greedy.problem != null) continue
            val best = RoutePlanner.plan(route, vehicle, options, stations)
            assertSafe(best, options)
            // The search rounds battery levels down, so allow a minute of grid error
            assertTrue("${vehicle.id} from $start%", best.totalMinutes <= greedy.totalMinutes + 1.0)
            compared++
        }
        assertTrue(compared > 60)
    }

    @Test
    fun modes_eachWinOnTheirOwnMeasure() {
        for (route in routes) for (vehicle in VehicleCatalog.all) {
            fun plan(mode: OptimiseFor) =
                RoutePlanner.plan(route, vehicle, PlanOptions(startPercent = 50.0, optimiseFor = mode), stations)
            val fastest = plan(OptimiseFor.FASTEST)
            val fewest = plan(OptimiseFor.FEWEST_STOPS)
            val cheapest = plan(OptimiseFor.CHEAPEST)
            listOf(fastest, fewest, cheapest).forEach { assertSafe(it, PlanOptions(startPercent = 50.0)) }
            assertTrue(fewest.stops.size <= fastest.stops.size)
            assertTrue(fewest.stops.size <= cheapest.stops.size)
            assertTrue(cheapest.chargingCostRm <= fastest.chargingCostRm + 0.5)
            assertTrue(fastest.totalMinutes <= cheapest.totalMinutes + 1.0)
            assertTrue(fastest.totalMinutes <= fewest.totalMinutes + 1.0)
            assertEquals(OptimiseFor.CHEAPEST, cheapest.optimisedFor)
        }
    }

    @Test
    fun cheapest_canPreferALowerPrice_overSpeed() {
        val penang = routes[0]
        val tesla = VehicleCatalog.TESLA_MODEL_3
        val fastest = RoutePlanner.plan(penang, tesla, PlanOptions(startPercent = 85.0), stations)
        val cheapest = RoutePlanner.plan(
            penang, tesla, PlanOptions(startPercent = 85.0, optimiseFor = OptimiseFor.CHEAPEST), stations
        )
        assertTrue(cheapest.chargingCostRm < fastest.chargingCostRm)
        assertTrue(cheapest.stops.sumOf { it.pricePerKwh } < fastest.stops.sumOf { it.pricePerKwh })
    }

    @Test
    fun stops_listOtherChargersWithTheirChargingTime() {
        val plan = RoutePlanner.plan(routes[0], VehicleCatalog.byId("nissan_leaf"), PlanOptions(startPercent = 90.0), stations)
        val stop = plan.stops.first()
        assertTrue(stop.alternatives.isNotEmpty())
        stop.alternatives.forEach { alt ->
            assertNotEquals(stop.connector to stop.chargerKw, alt.connector to alt.chargerKw)
            assertTrue(alt.connector in VehicleCatalog.byId("nissan_leaf").connectors)
            // Slower chargers take longer for the same charge
            if (alt.effectiveKw < stop.effectiveKw) assertTrue(alt.minutes > stop.chargeMinutes)
            if (!alt.connector.isDc) assertTrue(alt.minutes > 30)
        }
        assertEquals(stop.alternatives.sortedBy { it.minutes }, stop.alternatives)
    }

    @Test
    fun conditions_changeThePlan_andStaySafe() {
        val penang = routes[0]
        val tesla = VehicleCatalog.TESLA_MODEL_3
        val samples = RouteSampler.forElevation(penang)
        val elevations = RouteFixtures.elevations()
        assertEquals(samples.size, elevations.size)
        val heavyRain = listOf(WeatherForecast(150.0, (0..96).map {
            HourlyWeather(1796688000L + it * 3600L, 33.0, 8.0, 0.0, 0.0, 65)
        }))
        val departure = 1796774400000L
        val options = PlanOptions(startPercent = 85.0)
        val flat = RoutePlanner.plan(penang, tesla, options, stations)
        val wet = RoutePlanner.plan(
            penang, tesla, options, stations,
            TripProfileBuilder.build(penang, tesla, samples, elevations, heavyRain, departure)
        )
        assertSafe(wet, options)
        assertTrue(wet.conditions!!.weatherKwh > 5.0)
        assertTrue(wet.stops.sumOf { it.energyKwh } > flat.stops.sumOf { it.energyKwh } + 5.0)
    }
}
