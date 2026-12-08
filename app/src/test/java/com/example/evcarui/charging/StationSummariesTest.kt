package com.example.evcarui.charging

import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.data.ChargingStationEntity
import com.example.evcarui.data.StationWithChargers
import com.example.evcarui.settings.ChargingConnector
import com.example.evcarui.settings.ChargingConnector.CCS
import com.example.evcarui.settings.ChargingConnector.TYPE_2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StationSummariesTest {

    private val now = 1_000_000_000L
    private val noon = 12 * 60
    private val here = LatLng(3.0, 101.0)

    private fun station(id: Long, lat: Double, opens: Int? = null, closes: Int? = null) =
        ChargingStationEntity(
            id = id, name = "S$id", operatorName = "Op", address = "Addr", latitude = lat,
            longitude = 101.0, opensAtMinute = opens, closesAtMinute = closes,
            facilities = emptyList(), nearbyPlaces = emptyList(), queueLength = 0,
            availabilityUpdatedAt = now
        )

    private fun charger(
        id: Long, stationId: Long, connector: ChargingConnector, kw: Double,
        status: ChargerStatus = ChargerStatus.AVAILABLE, price: Double = 1.0
    ) = ChargerEntity(
        id = id, stationId = stationId, label = "Bay $id", connector = connector, powerKw = kw,
        pricePerKwh = price, status = status,
        occupiedUntilMillis = if (status == ChargerStatus.OCCUPIED) now + 600_000 else null
    )

    private val near = StationWithChargers(
        station(1, 3.01),
        listOf(charger(11, 1, CCS, 50.0, price = 1.2), charger(12, 1, TYPE_2, 22.0, ChargerStatus.OCCUPIED, 0.9))
    )
    private val far = StationWithChargers(
        station(2, 3.10),
        listOf(charger(21, 2, CCS, 150.0, ChargerStatus.OCCUPIED))
    )

    @Test
    fun noFilter_returnsAll_sortedByDistance() {
        val result = StationSummaries.build(listOf(far, near), here, StationFilter(), now, noon)
        assertEquals(listOf(1L, 2L), result.map { it.station.id })
        assertTrue(result[0].distanceKm < result[1].distanceKm)
    }

    @Test
    fun summary_countsPricesAndPower() {
        val s = StationSummaries.build(listOf(near), here, StationFilter(), now, noon).single()
        assertEquals(1, s.availableCount)
        assertEquals(2, s.totalCount)
        assertEquals(50.0, s.maxPowerKw, 0.0)
        assertEquals(0.9, s.minPricePerKwh, 0.0)
        assertEquals(StationAvailability.AVAILABLE, s.availability)
        assertEquals(setOf(ChargingLevel.LEVEL_2, ChargingLevel.DC_FAST), s.levels)
        assertEquals(0, s.waitMinutes)
    }

    @Test
    fun filterConditions_mustMatchTheSameCharger() {
        // "Type 2 and at least 50 kW": station 1 has Type 2 (22 kW) and a 50 kW CCS, but no single charger has both
        val filter = StationFilter(connectors = setOf(TYPE_2), minPowerKw = 50.0)
        assertTrue(StationSummaries.build(listOf(near), here, filter, now, noon).isEmpty())
    }

    @Test
    fun countsRefer_onlyToMatchingChargers() {
        val filter = StationFilter(connectors = setOf(TYPE_2))
        val s = StationSummaries.build(listOf(near), here, filter, now, noon).single()
        assertEquals(0, s.availableCount)
        assertEquals(1, s.totalCount)
        assertEquals(StationAvailability.BUSY, s.availability)
        assertEquals(10, s.waitMinutes)
    }

    @Test
    fun availableNowOnly_hidesBusyAndClosedStations() {
        val closedNow = StationWithChargers(
            station(3, 3.02, opens = 13 * 60, closes = 22 * 60),
            listOf(charger(31, 3, CCS, 60.0))
        )
        val filter = StationFilter(availableNowOnly = true)
        val result = StationSummaries.build(listOf(near, far, closedNow), here, filter, now, noon)
        assertEquals(listOf(1L), result.map { it.station.id })
    }

    @Test
    fun levelFilter_usesPowerAndConnector() {
        val slow = StationWithChargers(station(4, 3.0), listOf(charger(41, 4, TYPE_2, 3.7)))
        val filter = StationFilter(levels = setOf(ChargingLevel.LEVEL_1))
        assertEquals(listOf(4L), StationSummaries.build(listOf(near, slow), here, filter, now, noon).map { it.station.id })
    }

    @Test
    fun allOutOfService_isUnavailable_withNoWaitEstimate() {
        val broken = StationWithChargers(station(5, 3.0), listOf(charger(51, 5, CCS, 50.0, ChargerStatus.OUT_OF_SERVICE)))
        val s = StationSummaries.build(listOf(broken), here, StationFilter(), now, noon).single()
        assertEquals(StationAvailability.UNAVAILABLE, s.availability)
        assertNull(s.waitMinutes)
    }

    @Test
    fun openingHours_includingOvernight() {
        val day = station(6, 3.0, opens = 10 * 60, closes = 22 * 60)
        assertTrue(StationSummaries.isOpen(day, 10 * 60))
        assertFalse(StationSummaries.isOpen(day, 22 * 60))
        assertFalse(StationSummaries.isOpen(day, 9 * 60 + 59))

        val night = station(7, 3.0, opens = 22 * 60, closes = 6 * 60)
        assertTrue(StationSummaries.isOpen(night, 23 * 60))
        assertTrue(StationSummaries.isOpen(night, 60))
        assertFalse(StationSummaries.isOpen(night, noon))

        assertTrue(StationSummaries.isOpen(station(8, 3.0), noon)) // 24 hours
    }
}
