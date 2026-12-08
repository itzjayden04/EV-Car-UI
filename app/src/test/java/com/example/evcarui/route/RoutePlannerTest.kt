package com.example.evcarui.route

import com.example.evcarui.charging.ChargerStatus
import com.example.evcarui.charging.LatLng
import com.example.evcarui.settings.ChargingConnector
import com.example.evcarui.vehicle.VehicleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoutePlannerTest {

    private val penang = RouteFixtures.osrm("kl_penang")
    private val stations = RouteFixtures.stations()
    private val tesla = VehicleCatalog.TESLA_MODEL_3
    private val leaf = VehicleCatalog.byId("nissan_leaf")

    private fun assertSafe(plan: RoutePlan, reserve: Double = 10.0) {
        assertNull(plan.problem)
        assertTrue(plan.arrivalPercent >= reserve - 1e-6)
        plan.stops.forEach { assertTrue(it.stationName, it.arrivePercent >= reserve - 1e-6) }
        assertEquals(plan.stops.sortedBy { it.alongKm }, plan.stops)
    }

    @Test
    fun shortTrip_needsNoStops() {
        val route = HighwayNetwork.route(LatLng(3.1343, 101.6866), LatLng(2.9384, 101.6922))
        val plan = RoutePlanner.plan(route, tesla, PlanOptions(startPercent = 85.0), stations)
        assertSafe(plan)
        assertTrue(plan.stops.isEmpty())
        assertEquals(85.0 - route.distanceKm * tesla.percentPerKm, plan.arrivalPercent, 1e-9)
    }

    @Test
    fun klToPenang_tesla_oneStop_chargingOnlyWhatIsNeeded() {
        val plan = RoutePlanner.plan(penang, tesla, PlanOptions(startPercent = 85.0), stations)
        assertSafe(plan)
        val stop = plan.stops.single()
        assertTrue(stop.connector == ChargingConnector.CCS && stop.chargerKw >= 120)
        // Charges only what the rest of the trip needs plus a small margin, not to 80 %
        assertTrue(stop.departPercent < 80)
        assertEquals(10.0 + RouteOptimizer.MARGIN_PERCENT, plan.arrivalPercent, 1.0)
        assertTrue(stop.chargeMinutes in 1.0..40.0)
        assertTrue(stop.costRm > 0)
        assertEquals(plan.geometry.durationMinutes + plan.stops.sumOf { it.detourKm } / 40.0 * 60, plan.drivingMinutes, 1e-6)
    }

    @Test
    fun leaf_needsMoreStops_andOnlyUsesChademo() {
        val plan = RoutePlanner.plan(penang, leaf, PlanOptions(startPercent = 90.0), stations)
        assertSafe(plan)
        assertTrue(plan.stops.size >= 2)
        assertTrue(plan.stops.all { it.connector == ChargingConnector.CHADEMO })
        assertTrue(plan.stops.all { it.effectiveKw <= 50.0 })
    }

    @Test
    fun higherReserve_isRespected() {
        val plan = RoutePlanner.plan(penang, tesla, PlanOptions(startPercent = 85.0, reservePercent = 20.0), stations)
        assertSafe(plan, reserve = 20.0)
    }

    @Test
    fun outOfServiceStations_areSkipped() {
        val broken = RouteFixtures.withStatus(stations, ChargerStatus.OUT_OF_SERVICE) { it.station.name.contains("Tapah") }
        val plan = RoutePlanner.plan(penang, tesla, PlanOptions(startPercent = 85.0), broken)
        assertSafe(plan)
        assertTrue(plan.stops.none { it.stationName.contains("Tapah") })
    }

    @Test
    fun slowAcStops_areAvoided_whenADcChargerIsInReach() {
        // Gunung Semanggol's CHAdeMO is broken; its Type 2 still works but a Leaf draws only 6.6 kW there
        val broken = stations.map { s ->
            if (!s.station.name.contains("Gunung Semanggol")) s
            else s.copy(chargers = s.chargers.map {
                if (it.connector == ChargingConnector.CHADEMO) it.copy(status = ChargerStatus.OUT_OF_SERVICE) else it
            })
        }
        val plan = RoutePlanner.plan(penang, leaf, PlanOptions(startPercent = 90.0), broken)
        assertSafe(plan)
        assertTrue(plan.stops.all { it.connector == ChargingConnector.CHADEMO })
        assertTrue(plan.stops.all { it.chargeMinutes < 45 })
    }

    @Test
    fun noChargersInReach_reportsTheProblem() {
        val plan = RoutePlanner.plan(penang, tesla, PlanOptions(startPercent = 50.0), emptyList())
        assertEquals(PlanProblem.NO_REACHABLE_CHARGER, plan.problem)
        // 40 % above the reserve at 0.267 %/km ≈ 150 km
        assertEquals(150.0, plan.problemAtKm!!, 1.0)
    }

    @Test
    fun startBelowReserve_isReported() {
        val plan = RoutePlanner.plan(penang, tesla, PlanOptions(startPercent = 8.0), stations)
        assertEquals(PlanProblem.START_BELOW_RESERVE, plan.problem)
    }

    @Test
    fun hotelPreference_picksAStationWithAHotel() {
        val plan = RoutePlanner.plan(
            penang, tesla, PlanOptions(startPercent = 85.0, pitStops = setOf(PitStopType.HOTEL)), stations
        )
        assertSafe(plan)
        assertTrue(plan.stops.single().pitStops.any { it.type == "Hotel" })
        // Without the preference, the planner drives further before stopping
        val plain = RoutePlanner.plan(penang, tesla, PlanOptions(startPercent = 85.0), stations)
        assertTrue(plain.stops.single().alongKm > plan.stops.single().alongKm)
    }

    @Test
    fun timesAndCosts_addUp() {
        val plan = RoutePlanner.plan(penang, leaf, PlanOptions(startPercent = 90.0), stations)
        assertEquals(plan.stops.sumOf { it.chargeMinutes }, plan.chargingMinutes, 1e-9)
        assertEquals(plan.stops.sumOf { it.costRm }, plan.chargingCostRm, 1e-9)
        assertEquals(plan.drivingMinutes + plan.chargingMinutes, plan.totalMinutes, 1e-9)
        val arrivals = plan.stops.map { it.arriveAfterMinutes }
        assertEquals(arrivals.sorted(), arrivals)
    }
}
