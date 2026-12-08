package com.example.evcarui.charging

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.evcarui.ActivityLogRepository
import com.example.evcarui.R
import com.example.evcarui.TestSingletons
import com.example.evcarui.VehicleStateRepository
import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.data.EVCarDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/** The full reservation → charging → payment lifecycle against a real SQLite database. */
@RunWith(RobolectricTestRunner::class)
class ChargingSessionRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo = ChargingSessionRepository
    private val now = 1_800_000_000_000L
    private lateinit var dcCharger: ChargerEntity
    private lateinit var otherCharger: ChargerEntity

    @Before
    fun setUp() = runBlocking {
        ChargingRepository.observeStations(context).first() // seed demo data
        val dao = EVCarDatabase.getInstance(context).chargingStationDao()
        val chargers = dao.getAll().flatMap { it.chargers }
        // Make two chargers predictably free
        dcCharger = chargers.first { it.connector.isDc && it.powerKw == 50.0 }
            .copy(status = ChargerStatus.AVAILABLE, occupiedUntilMillis = null)
        otherCharger = chargers.first { it.id != dcCharger.id }
            .copy(status = ChargerStatus.AVAILABLE, occupiedUntilMillis = null)
        dao.updateChargers(listOf(dcCharger, otherCharger))
        VehicleStateRepository(context).batteryPercent = 40.0
    }

    @After
    fun tearDown() = TestSingletons.reset()

    private suspend fun charger(id: Long) = EVCarDatabase.getInstance(context).chargingStationDao().getCharger(id)!!
    private suspend fun session(id: Long) = EVCarDatabase.getInstance(context).chargingSessionDao().get(id)!!
    private fun id(result: SessionResult) = (result as SessionResult.Success).sessionId

    @Test
    fun reserve_locksCharger_andBlocksASecondSession() = runBlocking {
        val id = id(repo.reserve(context, dcCharger.id, now))

        assertEquals(SessionStatus.RESERVED, session(id).status)
        assertEquals(now + ChargingSessionRepository.RESERVATION_HOLD_MILLIS, session(id).reservationExpiresAt)
        assertEquals(ChargerStatus.OCCUPIED, charger(dcCharger.id).status)

        val second = repo.reserve(context, otherCharger.id, now)
        assertEquals(SessionResult.Failure(R.string.session_error_active_exists), second)
    }

    @Test
    fun cannotReserveAChargerInUse() = runBlocking {
        EVCarDatabase.getInstance(context).chargingStationDao().updateChargers(
            listOf(dcCharger.copy(status = ChargerStatus.OCCUPIED, occupiedUntilMillis = now + 600_000))
        )
        assertEquals(SessionResult.Failure(R.string.session_error_charger_unavailable), repo.reserve(context, dcCharger.id, now))
    }

    @Test
    fun targetMustBeAboveCurrentBattery() = runBlocking {
        assertEquals(
            SessionResult.Failure(R.string.session_error_target_too_low),
            repo.startCharging(context, dcCharger.id, targetPercent = 40, now = now)
        )
    }

    @Test
    fun reserved_thenCharge_thenStop_billsEnergyPlusFeePlusSst_andUpdatesBattery() = runBlocking {
        val id = id(repo.reserve(context, dcCharger.id, now))
        repo.startReserved(context, id, targetPercent = 80, now = now + 1_000)
        assertEquals(SessionStatus.CHARGING, session(id).status)

        // 10 real seconds = 10 simulated minutes; the battery passes 50 % so the taper applies
        repo.stopCharging(context, id, now = now + 11_000)
        val done = session(id)

        assertEquals(SessionStatus.COMPLETED, done.status)
        val sim = ChargingSimulator.simulate(40.0, 80.0, 50.0, isDc = true, minutes = 10.0)
        assertEquals(sim.energyKwh, done.energyKwh!!, 1e-6)
        assertTrue(done.energyKwh!! < 50.0 * 10 / 60) // less than a flat 50 kW would give
        val expected = PaymentCalculator.calculate(done.energyKwh!!, done.pricePerKwh, wasReserved = true)
        assertEquals(1.00, done.reservationFee, 1e-9)
        assertEquals(expected.total, done.total!!, 1e-9)
        assertEquals(done.endBatteryPercent!!, VehicleStateRepository(context).batteryPercent, 0.01)
        assertEquals(ChargerStatus.AVAILABLE, charger(dcCharger.id).status)
    }

    @Test
    fun sync_completesAtTheMomentTheTargetWasReached() = runBlocking {
        val id = id(repo.startCharging(context, dcCharger.id, targetPercent = 60, now = now))
        val end = ChargingSessionRepository.expectedEnd(session(id))

        repo.sync(context, now = end - 1)
        assertEquals(SessionStatus.CHARGING, session(id).status)

        repo.sync(context, now = end + 3_600_000) // user comes back an hour later
        val done = session(id)
        assertEquals(SessionStatus.COMPLETED, done.status)
        assertEquals(end, done.endedAt)
        assertEquals(60.0, done.endBatteryPercent!!, 1e-6)
        assertEquals(12.0, done.energyKwh!!, 1e-6) // 20 % of 60 kWh
        assertEquals(0.0, done.reservationFee, 0.0)
    }

    @Test
    fun chargingTo100_recordsAFullCharge_forVehicleHealth() = runBlocking {
        com.example.evcarui.health.VehicleHealthRepository.ensureSeeded(context, now)
        val id = id(repo.startCharging(context, dcCharger.id, targetPercent = 100, now = now))
        val end = ChargingSessionRepository.expectedEnd(session(id))
        repo.sync(context, now = end + 60_000)
        assertEquals(end, com.example.evcarui.health.VehicleHealthState(context).lastFullChargeAt)
        val active = EVCarDatabase.getInstance(context).vehicleDiagnosticDao().getActive().map { it.code }
        assertTrue(com.example.evcarui.health.FaultCatalog.LFP_CALIBRATION !in active)
    }

    @Test
    fun stoppingAfterTheTarget_billsOnlyUpToTheTarget() = runBlocking {
        val id = id(repo.startCharging(context, dcCharger.id, targetPercent = 50, now = now))
        repo.stopCharging(context, id, now = now + 24 * 3_600_000L)
        assertEquals(6.0, session(id).energyKwh!!, 1e-6)
    }

    @Test
    fun reservation_expiresAfter15Minutes_andFreesTheCharger() = runBlocking {
        val id = id(repo.reserve(context, dcCharger.id, now))
        repo.sync(context, now + ChargingSessionRepository.RESERVATION_HOLD_MILLIS)
        assertEquals(SessionStatus.EXPIRED, session(id).status)
        assertEquals(ChargerStatus.AVAILABLE, charger(dcCharger.id).status)
        assertEquals(
            SessionResult.Failure(R.string.session_error_invalid_state),
            repo.startReserved(context, id, 80, now + ChargingSessionRepository.RESERVATION_HOLD_MILLIS + 1)
        )
    }

    @Test
    fun cancel_freesTheCharger_andAllowsANewSession() = runBlocking {
        val id = id(repo.reserve(context, dcCharger.id, now))
        repo.cancelReservation(context, id, now + 1_000)
        assertEquals(SessionStatus.CANCELLED, session(id).status)
        assertEquals(ChargerStatus.AVAILABLE, charger(dcCharger.id).status)
        assertTrue(repo.reserve(context, otherCharger.id, now + 2_000) is SessionResult.Success)
    }

    @Test
    fun pay_onlyOnce_withReference_andMovesToHistory() = runBlocking {
        val id = id(repo.startCharging(context, dcCharger.id, targetPercent = 60, now = now))
        assertEquals(
            SessionResult.Failure(R.string.session_error_invalid_state),
            repo.pay(context, id, PaymentMethod.CARD, now + 1_000) // still charging
        )
        repo.stopCharging(context, id, now + 5_000)
        assertNotNull(repo.observeActive(context).first()) // awaiting payment is still active

        repo.pay(context, id, PaymentMethod.E_WALLET, now + 6_000)
        val paid = session(id)
        assertEquals(SessionStatus.PAID, paid.status)
        assertEquals(PaymentMethod.E_WALLET.name, paid.paymentMethod)
        assertTrue(paid.paymentReference!!.startsWith("EV-"))
        assertNull(repo.observeActive(context).first())
        assertEquals(listOf(id), repo.observeHistory(context).first().map { it.id })
        assertEquals(
            SessionResult.Failure(R.string.session_error_invalid_state),
            repo.pay(context, id, PaymentMethod.CARD, now + 7_000)
        )
    }

    @Test
    fun availabilityRefresh_neverFreesTheUsersCharger() = runBlocking {
        repo.reserve(context, dcCharger.id, System.currentTimeMillis())
        repeat(20) { i ->
            ChargingRepository.refreshAvailability(context, random = Random(i))
            assertEquals(ChargerStatus.OCCUPIED, charger(dcCharger.id).status)
        }
    }

    @Test
    fun everyActionIsRecordedInActivityLogs() = runBlocking {
        val id = id(repo.reserve(context, dcCharger.id, now))
        repo.startReserved(context, id, 60, now + 1_000)
        repo.stopCharging(context, id, now + 5_000)
        repo.pay(context, id, PaymentMethod.CARD, now + 6_000)
        val statuses = ActivityLogRepository.observeLogs(context).first().map { it.activityStatus }
        assertEquals(listOf("Paid", "Completed", "Charging", "Reserved"), statuses)
    }
}
