package com.example.evcarui.route

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.evcarui.ActivityLogRepository
import com.example.evcarui.TestSingletons
import com.example.evcarui.vehicle.VehicleCatalog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Saving, replaying, renaming and deleting routes against a real SQLite database. */
@RunWith(RobolectricTestRunner::class)
class SavedRouteRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo = SavedRouteRepository
    private val georgeTown = Place("George Town", "Penang", 5.4141, 100.3327)
    private val klSentral = Place("KL Sentral", "Kuala Lumpur", 3.1343, 101.6866)
    private lateinit var plan: RoutePlan

    @Before
    fun setUp() {
        TestSingletons.reset()
        plan = RoutePlanner.plan(
            RouteFixtures.osrm("kl_penang"), VehicleCatalog.TESLA_MODEL_3, PlanOptions(startPercent = 85.0),
            RouteFixtures.stations()
        )
    }

    @After
    fun tearDown() = TestSingletons.reset()

    private fun request(from: Place? = klSentral) = RouteRequest(
        from = from,
        to = georgeTown,
        vehicleId = "nissan_leaf",
        batteryPercent = 90,
        reservePercent = 15,
        pitStops = setOf(PitStopType.HOTEL, PitStopType.FOOD),
        optimiseFor = OptimiseFor.CHEAPEST,
        departureMillis = 1_800_000_000_000L
    )

    @Test
    fun save_keepsTheChoices_andTheLastPlan() = runBlocking {
        val id = repo.save(context, "  Balik kampung ", request(), klSentral, plan, now = 1000L)
        val saved = repo.observeAll(context).first().single()
        assertEquals(id, saved.id)
        assertEquals("Balik kampung", saved.name)
        assertEquals(plan.distanceKm, saved.distanceKm, 1e-9)
        assertEquals(plan.totalMinutes, saved.totalMinutes!!, 1e-9)
        assertEquals(plan.stops.size, saved.stopCount)
        assertEquals(1000L, saved.lastUsedAt)
        assertEquals(1, repo.observeCount(context).first())

        // Replaying gives back the same choices, leaving now
        val replay = repo.toRequest(saved)
        assertEquals(request().copy(departureMillis = null, savedRouteId = id), replay)
    }

    @Test
    fun currentLocationStart_isLocatedAgainWhenReplayed() = runBlocking {
        val gps = Place("Current location", "", 3.15, 101.71)
        repo.save(context, "From here", request(from = null), gps, plan)
        val saved = repo.observeAll(context).first().single()
        assertTrue(saved.fromCurrentLocation)
        assertEquals(3.15, saved.fromLatitude, 1e-9)
        assertNull(repo.toRequest(saved).from)
    }

    @Test
    fun incompletePlan_isStoredWithoutATime() = runBlocking {
        val incomplete = plan.copy(problem = PlanProblem.NO_REACHABLE_CHARGER, problemAtKm = 150.0)
        repo.save(context, "Kota Bharu", request(), klSentral, incomplete)
        assertNull(repo.observeAll(context).first().single().totalMinutes)
    }

    @Test
    fun planningAgain_updatesNumbers_andMovesTheRouteToTheTop() = runBlocking {
        val first = repo.save(context, "First", request(), klSentral, plan, now = 1000L)
        repo.save(context, "Second", request(), klSentral, plan, now = 2000L)
        assertEquals(listOf("Second", "First"), repo.observeAll(context).first().map { it.name })

        val longer = plan.copy(chargingCostRm = 99.0)
        repo.recordPlanned(context, first, longer, now = 3000L)
        val routes = repo.observeAll(context).first()
        assertEquals(listOf("First", "Second"), routes.map { it.name })
        assertEquals(99.0, routes.first().chargingCostRm, 1e-9)
    }

    @Test
    fun rename_deleteAndUndo_areLogged() = runBlocking {
        repo.save(context, "Trip", request(), klSentral, plan)
        val saved = repo.observeAll(context).first().single()
        repo.rename(context, saved, "Penang holiday")
        val renamed = repo.observeAll(context).first().single()
        assertEquals("Penang holiday", renamed.name)

        repo.delete(context, renamed)
        assertTrue(repo.observeAll(context).first().isEmpty())
        repo.restore(context, renamed)
        assertEquals(renamed, repo.observeAll(context).first().single())

        val logs = ActivityLogRepository.observeLogs(context).first().map { it.activityName }
        assertTrue(logs.containsAll(listOf("Route saved", "Route renamed", "Route deleted", "Route restored")))
    }

    @Test
    fun defaultName_usesThePlaces() {
        assertEquals("KL Sentral → George Town", repo.defaultName(klSentral, request()))
        assertEquals("Current location → George Town", repo.defaultName(Place("Current location", "", 3.1, 101.6), request(from = null)))
    }
}
