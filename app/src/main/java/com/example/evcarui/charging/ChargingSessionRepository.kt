package com.example.evcarui.charging

import android.content.Context
import androidx.annotation.StringRes
import androidx.room.withTransaction
import com.example.evcarui.ActivityLogRepository
import com.example.evcarui.NotificationHelper
import com.example.evcarui.R
import com.example.evcarui.VehicleStateRepository
import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.data.ChargingSessionEntity
import com.example.evcarui.data.EVCarDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

/** Outcome of a session action: the session id, or a message explaining why it was refused. */
sealed interface SessionResult {
    data class Success(val sessionId: Long) : SessionResult
    data class Failure(@StringRes val message: Int) : SessionResult
}

/**
 * Reservations, charging sessions and payments (all simulated).
 *
 * Rules enforced here, not in the screens:
 * - only one active session (reserved, charging or awaiting payment) at a time;
 * - only a free charger can be reserved or started;
 * - the target battery level must be above the current level;
 * - each action is only allowed from the right state (see [SessionStatus]).
 *
 * While a charger is reserved or in use it is marked OCCUPIED in the stations
 * table, so other screens (and the availability simulator) treat it as taken.
 * Every action is also recorded in the Activity Logs.
 */
object ChargingSessionRepository {

    /** How long a reservation holds a charger (real time). */
    const val RESERVATION_HOLD_MILLIS = 15 * 60_000L

    private const val NOTIFICATION_ID_CHARGING_COMPLETE = 1002
    const val DEFAULT_TARGET_PERCENT = 80

    private val mutex = Mutex()

    fun observeActive(context: Context): Flow<ChargingSessionEntity?> =
        EVCarDatabase.getInstance(context).chargingSessionDao().observeActive()

    fun observe(context: Context, sessionId: Long): Flow<ChargingSessionEntity?> =
        EVCarDatabase.getInstance(context).chargingSessionDao().observe(sessionId)

    fun observeHistory(context: Context): Flow<List<ChargingSessionEntity>> =
        EVCarDatabase.getInstance(context).chargingSessionDao().observeHistory()

    // ---------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------

    /** Holds a free charger for [RESERVATION_HOLD_MILLIS]. */
    suspend fun reserve(context: Context, chargerId: Long, now: Long = System.currentTimeMillis()): SessionResult =
        mutex.withLock {
            val db = EVCarDatabase.getInstance(context)
            checkCanStartNew(db, chargerId, now)?.let { return it }
            val (stationName, charger) = loadCharger(db, chargerId) ?: return SessionResult.Failure(R.string.session_error_not_found)

            val expires = now + RESERVATION_HOLD_MILLIS
            val id = db.withTransaction {
                val id = db.chargingSessionDao().insert(
                    newSession(stationName, charger, SessionStatus.RESERVED, now).copy(
                        reservedAt = now, reservationExpiresAt = expires
                    )
                )
                lockCharger(db, charger, until = expires)
                id
            }
            log(context, "📍", "Charger reserved · $stationName", "Reserved")
            SessionResult.Success(id)
        }

    /** Starts charging on a free charger, without a reservation. */
    suspend fun startCharging(
        context: Context,
        chargerId: Long,
        targetPercent: Int,
        now: Long = System.currentTimeMillis()
    ): SessionResult = mutex.withLock {
        val db = EVCarDatabase.getInstance(context)
        checkCanStartNew(db, chargerId, now)?.let { return it }
        val (stationName, charger) = loadCharger(db, chargerId) ?: return SessionResult.Failure(R.string.session_error_not_found)
        val battery = VehicleStateRepository(context).batteryPercent
        if (targetPercent <= battery) return SessionResult.Failure(R.string.session_error_target_too_low)

        val session = newSession(stationName, charger, SessionStatus.CHARGING, now).copy(
            startedAt = now, startBatteryPercent = battery, targetBatteryPercent = targetPercent
        )
        val id = db.withTransaction {
            val id = db.chargingSessionDao().insert(session)
            lockCharger(db, charger, until = expectedEnd(session))
            id
        }
        log(context, "⚡", "Charging started · $stationName", "Charging")
        SessionResult.Success(id)
    }

    /** Starts charging on the charger the user reserved. */
    suspend fun startReserved(
        context: Context,
        sessionId: Long,
        targetPercent: Int,
        now: Long = System.currentTimeMillis()
    ): SessionResult = mutex.withLock {
        val db = EVCarDatabase.getInstance(context)
        val dao = db.chargingSessionDao()
        val session = dao.get(sessionId) ?: return SessionResult.Failure(R.string.session_error_not_found)
        if (session.status != SessionStatus.RESERVED) return SessionResult.Failure(R.string.session_error_invalid_state)
        if (now >= (session.reservationExpiresAt ?: 0L)) {
            expire(context, db, session)
            return SessionResult.Failure(R.string.session_error_reservation_expired)
        }
        val battery = VehicleStateRepository(context).batteryPercent
        if (targetPercent <= battery) return SessionResult.Failure(R.string.session_error_target_too_low)

        val charging = session.copy(
            status = SessionStatus.CHARGING, startedAt = now,
            startBatteryPercent = battery, targetBatteryPercent = targetPercent
        )
        db.withTransaction {
            dao.update(charging)
            db.chargingStationDao().getCharger(session.chargerId)?.let { lockCharger(db, it, expectedEnd(charging)) }
        }
        log(context, "⚡", "Charging started · ${session.stationName}", "Charging")
        SessionResult.Success(sessionId)
    }

    /** Stops charging now; the session then awaits payment. */
    suspend fun stopCharging(context: Context, sessionId: Long, now: Long = System.currentTimeMillis()): SessionResult =
        mutex.withLock {
            val db = EVCarDatabase.getInstance(context)
            val session = db.chargingSessionDao().get(sessionId) ?: return SessionResult.Failure(R.string.session_error_not_found)
            if (session.status != SessionStatus.CHARGING) return SessionResult.Failure(R.string.session_error_invalid_state)
            // If the target was already reached, the session ended at that moment, not now
            complete(context, db, session, minOf(now, expectedEnd(session)))
            SessionResult.Success(sessionId)
        }

    suspend fun cancelReservation(context: Context, sessionId: Long, now: Long = System.currentTimeMillis()): SessionResult =
        mutex.withLock {
            val db = EVCarDatabase.getInstance(context)
            val session = db.chargingSessionDao().get(sessionId) ?: return SessionResult.Failure(R.string.session_error_not_found)
            if (session.status != SessionStatus.RESERVED) return SessionResult.Failure(R.string.session_error_invalid_state)
            db.withTransaction {
                db.chargingSessionDao().update(session.copy(status = SessionStatus.CANCELLED, endedAt = now))
                releaseCharger(db, session.chargerId)
            }
            log(context, "✖️", "Reservation cancelled · ${session.stationName}", "Cancelled")
            SessionResult.Success(sessionId)
        }

    /** Records a simulated payment. No money is charged. */
    suspend fun pay(
        context: Context,
        sessionId: Long,
        method: PaymentMethod,
        now: Long = System.currentTimeMillis()
    ): SessionResult = mutex.withLock {
        val db = EVCarDatabase.getInstance(context)
        val session = db.chargingSessionDao().get(sessionId) ?: return SessionResult.Failure(R.string.session_error_not_found)
        if (session.status != SessionStatus.COMPLETED) return SessionResult.Failure(R.string.session_error_invalid_state)
        val reference = String.format(Locale.US, "EV-%06d-%04X", session.id, now and 0xFFFF)
        db.chargingSessionDao().update(
            session.copy(
                status = SessionStatus.PAID, paymentMethod = method.name,
                paymentReference = reference, paidAt = now
            )
        )
        log(context, "💳", "Paid RM ${ChargingFormat.price(session.total ?: 0.0)} · ${session.stationName}", "Paid")
        SessionResult.Success(sessionId)
    }

    /**
     * Applies what happened while nobody was looking: expired reservations, and
     * sessions that reached their target. Screens call this every few seconds.
     */
    suspend fun sync(context: Context, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val db = EVCarDatabase.getInstance(context)
        val session = db.chargingSessionDao().getActive() ?: return@withLock
        when (session.status) {
            SessionStatus.RESERVED ->
                if (now >= (session.reservationExpiresAt ?: 0L)) expire(context, db, session)

            SessionStatus.CHARGING -> {
                val end = expectedEnd(session)
                if (now >= end) {
                    complete(context, db, session, end)
                    // Shown only if notifications are enabled in Settings
                    NotificationHelper.notify(
                        context, NOTIFICATION_ID_CHARGING_COMPLETE,
                        context.getString(R.string.session_complete_notification_title),
                        context.getString(
                            R.string.session_complete_notification_message,
                            session.targetBatteryPercent ?: 100, session.stationName
                        )
                    )
                }
            }

            else -> Unit
        }
    }

    // ---------------------------------------------------------------------
    // Pure helpers (also used by the screens)
    // ---------------------------------------------------------------------

    /** Live battery state of a charging session at [now]. */
    fun liveState(session: ChargingSessionEntity, now: Long): ChargeState? {
        val started = session.startedAt ?: return null
        return ChargingSimulator.simulate(
            startPercent = session.startBatteryPercent ?: return null,
            targetPercent = (session.targetBatteryPercent ?: return null).toDouble(),
            chargerKw = session.powerKw,
            isDc = session.connector.isDc,
            minutes = ChargingSimulator.simulatedMinutes(now - started)
        )
    }

    /** Real time at which the session will reach its target. */
    fun expectedEnd(session: ChargingSessionEntity): Long {
        val minutes = ChargingSimulator.minutesToTarget(
            session.startBatteryPercent ?: 0.0,
            (session.targetBatteryPercent ?: 0).toDouble(),
            session.powerKw,
            session.connector.isDc
        )
        return (session.startedAt ?: 0L) + ChargingSimulator.realMillis(minutes)
    }

    /** The charger held by the active session and until when, for the availability simulator. */
    suspend fun lockedCharger(context: Context): Pair<Long, Long>? {
        val session = EVCarDatabase.getInstance(context).chargingSessionDao().getActive() ?: return null
        return when (session.status) {
            SessionStatus.RESERVED -> session.chargerId to (session.reservationExpiresAt ?: return null)
            SessionStatus.CHARGING -> session.chargerId to expectedEnd(session)
            else -> null
        }
    }

    // ---------------------------------------------------------------------
    // Internals
    // ---------------------------------------------------------------------

    private suspend fun checkCanStartNew(db: EVCarDatabase, chargerId: Long, now: Long): SessionResult.Failure? {
        if (db.chargingSessionDao().getActive() != null) return SessionResult.Failure(R.string.session_error_active_exists)
        val charger = db.chargingStationDao().getCharger(chargerId) ?: return SessionResult.Failure(R.string.session_error_not_found)
        if (QueueEstimator.effectiveStatus(charger, now).status != ChargerStatus.AVAILABLE) {
            return SessionResult.Failure(R.string.session_error_charger_unavailable)
        }
        return null
    }

    private suspend fun loadCharger(db: EVCarDatabase, chargerId: Long): Pair<String, ChargerEntity>? {
        val charger = db.chargingStationDao().getCharger(chargerId) ?: return null
        val station = db.chargingStationDao().getStation(charger.stationId) ?: return null
        return station.name to charger
    }

    private fun newSession(stationName: String, charger: ChargerEntity, status: SessionStatus, now: Long) =
        ChargingSessionEntity(
            status = status,
            stationId = charger.stationId,
            stationName = stationName,
            chargerId = charger.id,
            chargerLabel = charger.label,
            connector = charger.connector,
            powerKw = charger.powerKw,
            pricePerKwh = charger.pricePerKwh,
            createdAt = now
        )

    private suspend fun complete(context: Context, db: EVCarDatabase, session: ChargingSessionEntity, endTime: Long) {
        val state = liveState(session, endTime) ?: return
        val payment = PaymentCalculator.calculate(state.energyKwh, session.pricePerKwh, session.wasReserved)
        db.withTransaction {
            db.chargingSessionDao().update(
                session.copy(
                    status = SessionStatus.COMPLETED,
                    endedAt = endTime,
                    endBatteryPercent = state.batteryPercent,
                    energyKwh = state.energyKwh,
                    chargingMinutes = state.elapsedMinutes,
                    energyCost = payment.energyCost,
                    reservationFee = payment.reservationFee,
                    sst = payment.sst,
                    total = payment.total
                )
            )
            releaseCharger(db, session.chargerId)
        }
        VehicleStateRepository(context).batteryPercent = state.batteryPercent
        // A full charge lets an LFP battery recalibrate its charge estimate (Vehicle Health)
        if (state.batteryPercent >= 99.5) {
            runCatching { com.example.evcarui.health.VehicleHealthRepository.onFullCharge(context, endTime) }
        }
        log(
            context, "✅",
            "Charging completed · ${String.format(Locale.US, "%.1f", state.energyKwh)} kWh · ${session.stationName}",
            "Completed"
        )
    }

    private suspend fun expire(context: Context, db: EVCarDatabase, session: ChargingSessionEntity) {
        db.withTransaction {
            db.chargingSessionDao().update(
                session.copy(status = SessionStatus.EXPIRED, endedAt = session.reservationExpiresAt)
            )
            releaseCharger(db, session.chargerId)
        }
        log(context, "⌛", "Reservation expired · ${session.stationName}", "Expired")
    }

    private suspend fun lockCharger(db: EVCarDatabase, charger: ChargerEntity, until: Long) {
        db.chargingStationDao().updateChargers(
            listOf(charger.copy(status = ChargerStatus.OCCUPIED, occupiedUntilMillis = until))
        )
    }

    private suspend fun releaseCharger(db: EVCarDatabase, chargerId: Long) {
        val charger = db.chargingStationDao().getCharger(chargerId) ?: return
        db.chargingStationDao().updateChargers(
            listOf(charger.copy(status = ChargerStatus.AVAILABLE, occupiedUntilMillis = null))
        )
    }

    private suspend fun log(context: Context, icon: String, name: String, status: String) {
        runCatching { ActivityLogRepository.addLog(context, icon, name, status) }
    }
}
