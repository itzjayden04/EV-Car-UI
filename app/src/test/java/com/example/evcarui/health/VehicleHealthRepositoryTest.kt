package com.example.evcarui.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.evcarui.ActivityLogRepository
import com.example.evcarui.TestSingletons
import com.example.evcarui.data.EVCarDatabase
import com.example.evcarui.data.VehicleDiagnosticEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Demo history, scans and fault actions against a real SQLite database. */
@RunWith(RobolectricTestRunner::class)
class VehicleHealthRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo = VehicleHealthRepository
    private val day = 24 * 60 * 60 * 1000L
    private val now = 1_800_000_000_000L
    private val dao get() = EVCarDatabase.getInstance(context).vehicleDiagnosticDao()

    @Before
    fun setUp() = TestSingletons.reset()

    @After
    fun tearDown() = TestSingletons.reset()

    private suspend fun activeCodes() = dao.getActive().map { it.code }.toSet()

    @Test
    fun seed_createsTwoYearsOfHistory_andTheFirstScanFindings() = runBlocking {
        repo.ensureSeeded(context, now)
        val records = repo.observeHealthRecords(context).first()
        assertEquals(24, records.size) // monthly, from new to now
        assertEquals(100.0, records.first().stateOfHealth, 0.0)
        assertTrue(records.all { it.isDemo })
        val model = BatteryHealthModel.stateOfHealth(730.0, 38_400.0, 0.3)
        assertEquals(model, records.last().stateOfHealth, 0.5)
        assertEquals(
            setOf(FaultCatalog.TYRE_LOW_RL, FaultCatalog.CABIN_FILTER_DUE, FaultCatalog.LFP_CALIBRATION),
            activeCodes()
        )
        assertEquals(3, repo.observeCleared(context).first().size)
        assertEquals(now - 2 * day, VehicleHealthState(context).lastScanAt)
    }

    @Test
    fun seed_runsOnlyOnce() = runBlocking {
        repo.ensureSeeded(context, now)
        repo.ensureSeeded(context, now + day)
        assertEquals(24, dao.healthRecordCount())
        assertEquals(6, dao.count())
    }

    @Test
    fun inflatingTheTyres_clearsTheTyreFault_andAScanFindsNothingNew() = runBlocking {
        repo.ensureSeeded(context, now)
        val tyreFault = dao.getActive().single { it.code == FaultCatalog.TYRE_LOW_RL }
        assertTrue(repo.resolve(context, tyreFault.id, now))
        assertTrue(VehicleHealthState(context).tyres.all { kotlin.math.abs(it.pressureBar - HealthRules.RECOMMENDED_BAR) < 1e-6 })
        val cleared = dao.get(tyreFault.id)!!
        assertEquals(FaultStatus.CLEARED, cleared.status)
        assertEquals(now, cleared.clearedAt)
        assertEquals(context.getString(com.example.evcarui.R.string.fault_resolved_inflated), cleared.resolution)

        val result = repo.runScan(context, now + 1000)
        assertTrue(result.found.isEmpty())
        assertFalse(FaultCatalog.TYRE_LOW_RL in activeCodes())
        assertTrue(ActivityLogRepository.observeLogs(context).first().any { it.activityName == "Tyres inflated" })
    }

    @Test
    fun aNewLeak_isFoundByTheNextScan() = runBlocking {
        repo.ensureSeeded(context, now)
        val state = VehicleHealthState(context)
        state.tyres = state.tyres.map { if (it.position == TyrePosition.FRONT_RIGHT) it.copy(pressureBar = 2.0) else it }
        val result = repo.runScan(context, now)
        assertEquals(listOf(FaultCatalog.TYRE_VERY_LOW), result.found)
        assertEquals("FRONT_RIGHT", dao.getActive().single { it.code == FaultCatalog.TYRE_VERY_LOW }.detail)
        assertEquals(4, result.activeCount)
    }

    @Test
    fun scan_clearsFixedFaults_butNotStoredNotices() = runBlocking {
        repo.ensureSeeded(context, now)
        dao.insert(VehicleDiagnosticEntity(code = FaultCatalog.PACK_HOT_DC, detail = "47", status = FaultStatus.ACTIVE, detectedAt = now))
        // The rear-left tyre is pumped up outside the app
        val state = VehicleHealthState(context)
        state.tyres = state.tyres.map { it.copy(pressureBar = 2.9) }
        val result = repo.runScan(context, now)
        assertEquals(listOf(FaultCatalog.TYRE_LOW_RL), result.cleared)
        assertTrue(FaultCatalog.PACK_HOT_DC in activeCodes())
    }

    @Test
    fun markingTheFilterReplaced_resetsItsInterval() = runBlocking {
        repo.ensureSeeded(context, now)
        val filter = dao.getActive().single { it.code == FaultCatalog.CABIN_FILTER_DUE }
        assertTrue(repo.resolve(context, filter.id, now))
        val state = VehicleHealthState(context)
        assertEquals(now, state.cabinFilterReplacedAt)
        assertEquals(state.odometerKm, state.cabinFilterReplacedKm, 0.0)
        repo.runScan(context, now + 30 * day)
        assertFalse(FaultCatalog.CABIN_FILTER_DUE in activeCodes())
    }

    @Test
    fun clearCode_onlyForStoredNotices_andFullChargeFaultNeedsACharge() = runBlocking {
        repo.ensureSeeded(context, now)
        val id = dao.insert(VehicleDiagnosticEntity(code = FaultCatalog.TWELVE_VOLT_LOW, detail = "11.9", status = FaultStatus.ACTIVE, detectedAt = now))
        assertTrue(repo.resolve(context, id, now))
        assertEquals(FaultStatus.CLEARED, dao.get(id)!!.status)
        assertFalse(repo.resolve(context, id, now)) // already cleared

        val lfp = dao.getActive().single { it.code == FaultCatalog.LFP_CALIBRATION }
        assertFalse(repo.resolve(context, lfp.id, now))
        assertEquals(FaultStatus.ACTIVE, dao.get(lfp.id)!!.status)
    }

    @Test
    fun fullCharge_clearsTheCalibrationNotice() = runBlocking {
        repo.ensureSeeded(context, now)
        repo.onFullCharge(context, now)
        assertEquals(now, VehicleHealthState(context).lastFullChargeAt)
        assertFalse(FaultCatalog.LFP_CALIBRATION in activeCodes())
        val cleared = repo.observeCleared(context).first().first { it.code == FaultCatalog.LFP_CALIBRATION }
        assertEquals(context.getString(com.example.evcarui.R.string.fault_resolved_full_charge), cleared.resolution)
        // A week later it is due again
        repo.runScan(context, now + 7 * day)
        assertTrue(FaultCatalog.LFP_CALIBRATION in activeCodes())
    }

    @Test
    fun batteryCheck_addsAMeasurement_thatTheSnapshotUses() = runBlocking {
        repo.ensureSeeded(context, now)
        val record = repo.recordBatteryCheck(context, now)
        assertFalse(record.isDemo)
        assertEquals(25, dao.healthRecordCount())
        val snapshot = repo.snapshot(context, now)
        assertEquals(record.stateOfHealth, snapshot.stateOfHealth, 0.0)
        assertEquals(0.30, snapshot.fastChargeShare, 1e-9)
        assertEquals(730.0, snapshot.ageDays, 1e-9)
        assertTrue(snapshot.projection.withinWarranty)
        assertNotNull(snapshot.lastFullChargeAt)
    }
}
