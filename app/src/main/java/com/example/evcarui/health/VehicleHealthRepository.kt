package com.example.evcarui.health

import android.content.Context
import androidx.room.withTransaction
import com.example.evcarui.ActivityLogRepository
import com.example.evcarui.NotificationHelper
import com.example.evcarui.R
import com.example.evcarui.VehicleStateRepository
import com.example.evcarui.charging.SessionStatus
import com.example.evcarui.charging.isDc
import com.example.evcarui.data.BatteryHealthRecordEntity
import com.example.evcarui.data.EVCarDatabase
import com.example.evcarui.data.VehicleDiagnosticDao
import com.example.evcarui.data.VehicleDiagnosticEntity
import com.example.evcarui.vehicle.VehicleCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/** Everything the health screens show, computed from records and current readings. */
data class HealthSnapshot(
    val stateOfHealth: Double,
    val grade: BatteryHealthModel.Grade,
    val usableCapacityKwh: Double,
    val fullRangeKm: Double,
    val equivalentCycles: Double,
    val ageDays: Double,
    val odometerKm: Double,
    val fastChargeShare: Double,
    val lossPerYear: Double,
    val projection: BatteryHealthModel.Projection,
    val tyres: List<TyreReading>,
    val battery: BatteryDiagnostics,
    val lastScanAt: Long,
    val lastFullChargeAt: Long?
)

/** What a scan changed. */
data class ScanResult(val found: List<String>, val cleared: List<String>, val activeCount: Int)

/**
 * Vehicle health data: battery health records and fault codes in Room, current readings
 * in [VehicleHealthState]. All of it is demonstration data until the app is connected
 * to a real car (OBD-II or a manufacturer API); the screens say so.
 */
object VehicleHealthRepository {

    /** The dashboard's car. */
    val vehicle = VehicleCatalog.TESLA_MODEL_3

    const val DEMO_AGE_DAYS = 730L
    const val DEMO_ODOMETER_KM = 38_400.0

    /** Share of energy from DC fast chargers before the app was installed (demo history). */
    const val DEMO_FAST_CHARGE_SHARE = 0.30

    private const val DAY = 24 * 60 * 60 * 1000L
    private const val LOG_ICON = "🩺"
    private const val NOTIFICATION_ID = 1003

    private val mutex = Mutex()

    fun observeActive(context: Context): Flow<List<VehicleDiagnosticEntity>> = dao(context).observeActive()

    fun observeCleared(context: Context): Flow<List<VehicleDiagnosticEntity>> = dao(context).observeCleared()

    fun observeHealthRecords(context: Context): Flow<List<BatteryHealthRecordEntity>> = dao(context).observeHealthRecords()

    /**
     * First use: a two-year-old car with 38 400 km, monthly health records since new,
     * a few old fault codes, a slow leak in the rear-left tyre, a cabin filter that is
     * due, and a first scan two days ago.
     */
    suspend fun ensureSeeded(context: Context, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val state = VehicleHealthState(context)
        if (state.seeded) return@withLock
        val db = EVCarDatabase.getInstance(context)
        val dao = db.vehicleDiagnosticDao()
        val purchased = now - DEMO_AGE_DAYS * DAY
        state.purchasedAt = purchased
        state.odometerKm = DEMO_ODOMETER_KM
        state.tyres = listOf(
            TyreReading(TyrePosition.FRONT_LEFT, 2.88, VehicleHealthState.PARKED_TYRE_C),
            TyreReading(TyrePosition.FRONT_RIGHT, 2.90, VehicleHealthState.PARKED_TYRE_C),
            TyreReading(TyrePosition.REAR_LEFT, 2.52, VehicleHealthState.PARKED_TYRE_C),
            TyreReading(TyrePosition.REAR_RIGHT, 2.86, VehicleHealthState.PARKED_TYRE_C)
        )
        state.cabinFilterReplacedAt = now - 395 * DAY
        state.cabinFilterReplacedKm = 18_200.0
        state.lastFullChargeAt = now - 9 * DAY

        db.withTransaction {
            if (dao.healthRecordCount() == 0) dao.insertHealthRecords(demoHistory(purchased, now))
            if (dao.count() == 0) {
                dao.insertAll(
                    listOf(
                        cleared(FaultCatalog.TWELVE_VOLT_LOW, "11.9", now - 300 * DAY, now - 299 * DAY, "12 V battery recharged"),
                        cleared(FaultCatalog.CHARGE_PORT_LATCH, "", now - 120 * DAY, now - 120 * DAY, "Latched on the second try"),
                        cleared(FaultCatalog.PACK_HOT_DC, "47", now - 45 * DAY, now - 44 * DAY, "Pack cooled down; no action needed")
                    )
                )
            }
        }
        state.seeded = true
        scanLocked(context, now - 2 * DAY, notify = false, log = false)
    }

    /** Monthly measurements since new, following the model with small measurement noise. */
    fun demoHistory(purchased: Long, now: Long): List<BatteryHealthRecordEntity> {
        val random = Random(42)
        val months = ((now - purchased) / (30.44 * DAY)).toInt()
        return (0..months).map { month ->
            val at = purchased + (month * 30.44 * DAY).toLong()
            val ageDays = (at - purchased).toDouble() / DAY
            val km = DEMO_ODOMETER_KM * (at - purchased) / (now - purchased)
            val noise = if (month == 0) 0.0 else (random.nextDouble() - 0.5) * 0.5
            val soh = (BatteryHealthModel.stateOfHealth(ageDays, km, DEMO_FAST_CHARGE_SHARE) + noise).coerceAtMost(100.0)
            record(at, soh, km, isDemo = true)
        }
    }

    private fun record(at: Long, soh: Double, km: Double, isDemo: Boolean) = BatteryHealthRecordEntity(
        recordedAt = at,
        stateOfHealth = soh,
        capacityKwh = BatteryHealthModel.usableCapacityKwh(vehicle, soh),
        odometerKm = km,
        equivalentCycles = BatteryHealthModel.equivalentCycles(km, vehicle),
        isDemo = isDemo
    )

    private fun cleared(code: String, detail: String, detected: Long, cleared: Long, resolution: String) =
        VehicleDiagnosticEntity(
            code = code, detail = detail, status = FaultStatus.CLEARED,
            detectedAt = detected, clearedAt = cleared, resolution = resolution
        )

    /** Current figures for the health screens. */
    suspend fun snapshot(context: Context, now: Long = System.currentTimeMillis()): HealthSnapshot {
        ensureSeeded(context, now)
        val state = VehicleHealthState(context)
        val records = dao(context).observeHealthRecords().first()
        val ageDays = (now - state.purchasedAt).toDouble() / DAY
        val share = fastChargeShare(context)
        // The latest measurement is what the car reports; the model fills in if there is none
        val soh = records.lastOrNull()?.stateOfHealth
            ?: BatteryHealthModel.stateOfHealth(ageDays, state.odometerKm, share)
        val vehicleState = VehicleStateRepository(context)
        return HealthSnapshot(
            stateOfHealth = soh,
            grade = BatteryHealthModel.grade(soh),
            usableCapacityKwh = BatteryHealthModel.usableCapacityKwh(vehicle, soh),
            fullRangeKm = BatteryHealthModel.fullRangeKm(vehicle, soh),
            equivalentCycles = BatteryHealthModel.equivalentCycles(state.odometerKm, vehicle),
            ageDays = ageDays,
            odometerKm = state.odometerKm,
            fastChargeShare = share,
            lossPerYear = BatteryHealthModel.lossPerYear(soh, ageDays),
            projection = BatteryHealthModel.projectedAtWarrantyEnd(ageDays, state.odometerKm, share),
            tyres = state.tyres,
            battery = HealthRules.batteryDiagnostics(vehicle, vehicleState.batteryPercent, OUTSIDE_C, chargingKw = 0.0),
            lastScanAt = state.lastScanAt,
            lastFullChargeAt = state.lastFullChargeAt
        )
    }

    /**
     * Share of charging energy from DC fast chargers: the demo history before the app,
     * plus the charging sessions done in the app (Phase 3).
     */
    suspend fun fastChargeShare(context: Context): Double {
        val sessions = EVCarDatabase.getInstance(context).chargingSessionDao().observeHistory().first()
            .filter { it.status == SessionStatus.PAID || it.status == SessionStatus.COMPLETED }
        val historyKwh = DEMO_ODOMETER_KM * vehicle.whPerKm / 1000.0
        val appKwh = sessions.sumOf { it.energyKwh ?: 0.0 }
        val appDcKwh = sessions.filter { it.connector.isDc }.sumOf { it.energyKwh ?: 0.0 }
        return (historyKwh * DEMO_FAST_CHARGE_SHARE + appDcKwh) / (historyKwh + appKwh)
    }

    /** Runs the diagnostic rules: new faults become active, fixed ones are cleared. */
    suspend fun runScan(context: Context, now: Long = System.currentTimeMillis()): ScanResult {
        ensureSeeded(context, now)
        return mutex.withLock { scanLocked(context, now, notify = true, log = true) }
    }

    private suspend fun scanLocked(context: Context, now: Long, notify: Boolean, log: Boolean): ScanResult {
        val state = VehicleHealthState(context)
        val dao = dao(context)
        val findings = HealthRules.scan(
            HealthRules.Inputs(
                tyres = state.tyres,
                now = now,
                odometerKm = state.odometerKm,
                cabinFilterReplacedAt = state.cabinFilterReplacedAt,
                cabinFilterReplacedKm = state.cabinFilterReplacedKm,
                lastFullChargeAt = state.lastFullChargeAt
            )
        )
        val active = dao.getActive()
        val activeCodes = active.map { it.code }.toSet()
        val found = findings.filter { it.code !in activeCodes }
        // Stored INFO codes (e.g. "pack hot during fast charging") are cleared by the user, not by a scan
        val cleared = active.filter { fault ->
            findings.none { it.code == fault.code } && FaultCatalog.get(fault.code)?.severity != FaultSeverity.INFO ||
                fault.code == FaultCatalog.LFP_CALIBRATION && findings.none { it.code == fault.code }
        }
        EVCarDatabase.getInstance(context).withTransaction {
            found.forEach {
                dao.insert(VehicleDiagnosticEntity(code = it.code, detail = it.detail, status = FaultStatus.ACTIVE, detectedAt = now))
            }
            cleared.forEach {
                dao.update(it.copy(status = FaultStatus.CLEARED, clearedAt = now, resolution = context.getString(R.string.fault_resolved_by_scan)))
            }
        }
        state.lastScanAt = now
        val activeCount = active.size + found.size - cleared.size
        if (log) {
            log(context, context.getString(R.string.health_log_scan), context.getString(R.string.health_log_scan_status, activeCount))
        }
        val serious = found.mapNotNull { FaultCatalog.get(it.code) }.filter { it.severity != FaultSeverity.INFO }
        if (notify && serious.isNotEmpty()) {
            NotificationHelper.notify(
                context, NOTIFICATION_ID,
                context.getString(R.string.health_notification_title),
                serious.joinToString(" · ") { context.getString(it.title) }
            )
        }
        return ScanResult(found.map { it.code }, cleared.map { it.code }, activeCount)
    }

    /** Fixes a fault the way its action says (inflate tyres, mark serviced, clear code). */
    suspend fun resolve(context: Context, faultId: Long, now: Long = System.currentTimeMillis()): Boolean = mutex.withLock {
        val dao = dao(context)
        val fault = dao.get(faultId) ?: return@withLock false
        if (fault.status != FaultStatus.ACTIVE) return@withLock false
        val definition = FaultCatalog.get(fault.code) ?: return@withLock false
        val state = VehicleHealthState(context)
        when (definition.action) {
            FaultAction.INFLATE_TYRES -> inflateLocked(context, now)
            FaultAction.MARK_SERVICED -> {
                state.cabinFilterReplacedAt = now
                state.cabinFilterReplacedKm = state.odometerKm
                dao.update(fault.copy(status = FaultStatus.CLEARED, clearedAt = now, resolution = context.getString(R.string.fault_resolved_serviced)))
                log(context, context.getString(R.string.health_log_serviced, context.getString(definition.title)), context.getString(R.string.health_log_done))
            }
            FaultAction.CLEAR_CODE -> {
                dao.update(fault.copy(status = FaultStatus.CLEARED, clearedAt = now, resolution = context.getString(R.string.fault_resolved_cleared)))
                log(context, context.getString(R.string.health_log_cleared, fault.code), context.getString(R.string.health_log_done))
            }
            // Fixed by charging to 100 %, see onFullCharge
            FaultAction.FIND_CHARGER -> return@withLock false
        }
        true
    }

    /** Inflates all four tyres to the recommended pressure (simulated) and clears tyre faults. */
    suspend fun inflateTyres(context: Context, now: Long = System.currentTimeMillis()) = mutex.withLock {
        inflateLocked(context, now)
    }

    private suspend fun inflateLocked(context: Context, now: Long) {
        val state = VehicleHealthState(context)
        state.tyres = state.tyres.map { it.copy(pressureBar = HealthRules.RECOMMENDED_BAR) }
        // Every tyre fault is fixed by the same inflation
        val dao = dao(context)
        dao.getActive().filter { FaultCatalog.get(it.code)?.system == VehicleSystem.TYRES }.forEach {
            dao.update(it.copy(status = FaultStatus.CLEARED, clearedAt = now, resolution = context.getString(R.string.fault_resolved_inflated)))
        }
        log(context, context.getString(R.string.health_log_inflated), context.getString(R.string.health_log_done))
    }

    /** Called when a charging session reaches 100 %: the LFP battery has recalibrated. */
    suspend fun onFullCharge(context: Context, now: Long = System.currentTimeMillis()) = mutex.withLock {
        VehicleHealthState(context).lastFullChargeAt = now
        val dao = dao(context)
        dao.getActive().filter { it.code == FaultCatalog.LFP_CALIBRATION }.forEach {
            dao.update(it.copy(status = FaultStatus.CLEARED, clearedAt = now, resolution = context.getString(R.string.fault_resolved_full_charge)))
        }
    }

    /** Takes a battery health measurement now and adds it to the history. */
    suspend fun recordBatteryCheck(context: Context, now: Long = System.currentTimeMillis()): BatteryHealthRecordEntity {
        ensureSeeded(context, now)
        val state = VehicleHealthState(context)
        val ageDays = (now - state.purchasedAt).toDouble() / DAY
        val soh = BatteryHealthModel.stateOfHealth(ageDays, state.odometerKm, fastChargeShare(context))
        val record = record(now, soh, state.odometerKm, isDemo = false)
        val id = dao(context).insertHealthRecord(record)
        log(
            context, context.getString(R.string.health_log_battery_check),
            String.format(java.util.Locale.US, "%.1f%%", soh)
        )
        return record.copy(id = id)
    }

    /** Fixed demo outside temperature, the same as the dashboard's. */
    const val OUTSIDE_C = 28.0

    private suspend fun log(context: Context, name: String, status: String) {
        try {
            ActivityLogRepository.addLog(context, LOG_ICON, name, status)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }

    private fun dao(context: Context): VehicleDiagnosticDao = EVCarDatabase.getInstance(context).vehicleDiagnosticDao()
}
