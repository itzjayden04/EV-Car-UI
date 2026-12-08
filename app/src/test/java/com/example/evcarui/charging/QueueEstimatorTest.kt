package com.example.evcarui.charging

import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.settings.ChargingConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueEstimatorTest {

    private val now = 1_000_000_000L
    private val minute = 60_000L

    private fun charger(
        status: ChargerStatus,
        minutesLeft: Long? = null,
        connector: ChargingConnector = ChargingConnector.CCS,
        id: Long = 1
    ) = ChargerEntity(
        id = id, stationId = 1, label = "Bay $id", connector = connector, powerKw = 50.0,
        pricePerKwh = 1.2, status = status,
        occupiedUntilMillis = minutesLeft?.let { now + it * minute }
    )

    @Test
    fun freeCharger_noQueue_meansNoWait() {
        assertEquals(0, QueueEstimator.estimateWaitMinutes(listOf(charger(ChargerStatus.AVAILABLE)), 0, now))
    }

    @Test
    fun allOccupied_waitForEarliestFinish() {
        val chargers = listOf(
            charger(ChargerStatus.OCCUPIED, 30, id = 1),
            charger(ChargerStatus.OCCUPIED, 12, id = 2)
        )
        assertEquals(12, QueueEstimator.estimateWaitMinutes(chargers, 0, now))
    }

    @Test
    fun queue_driversAheadTakeChargersInTurn() {
        // Chargers free at +10 and +20. Two drivers ahead:
        // driver 1 takes +10 (busy until +10+35 = +45), driver 2 takes +20 (until +55).
        // We get the charger free at +45.
        val chargers = listOf(
            charger(ChargerStatus.OCCUPIED, 10, id = 1),
            charger(ChargerStatus.OCCUPIED, 20, id = 2)
        )
        assertEquals(45, QueueEstimator.estimateWaitMinutes(chargers, 2, now))
    }

    @Test
    fun acChargers_useLongerSessions() {
        val chargers = listOf(charger(ChargerStatus.AVAILABLE, connector = ChargingConnector.TYPE_2))
        // One driver ahead takes the free AC charger for 120 minutes
        assertEquals(120, QueueEstimator.estimateWaitMinutes(chargers, 1, now))
    }

    @Test
    fun outOfServiceChargers_areIgnored() {
        val chargers = listOf(
            charger(ChargerStatus.OUT_OF_SERVICE, id = 1),
            charger(ChargerStatus.OCCUPIED, 5, id = 2)
        )
        assertEquals(5, QueueEstimator.estimateWaitMinutes(chargers, 0, now))
    }

    @Test
    fun noWorkingCharger_returnsNull() {
        assertNull(QueueEstimator.estimateWaitMinutes(listOf(charger(ChargerStatus.OUT_OF_SERVICE)), 0, now))
        assertNull(QueueEstimator.estimateWaitMinutes(emptyList(), 0, now))
    }

    @Test
    fun partialMinutes_roundUp() {
        val c = charger(ChargerStatus.OCCUPIED).copy(occupiedUntilMillis = now + 61_000)
        assertEquals(2, QueueEstimator.estimateWaitMinutes(listOf(c), 0, now))
    }

    @Test
    fun finishedSession_countsAsAvailable() {
        val stale = charger(ChargerStatus.OCCUPIED).copy(occupiedUntilMillis = now - 1)
        val effective = QueueEstimator.effectiveStatus(stale, now)
        assertEquals(ChargerStatus.AVAILABLE, effective.status)
        assertNull(effective.occupiedUntilMillis)
    }
}
