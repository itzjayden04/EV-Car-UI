package com.example.evcarui.charging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DemoDataTest {

    private val now = 1_000_000_000L
    private val stations = DemoStations.stations(now)
    private val chargers = DemoStations.chargers()

    @Test
    fun idsAreUnique_andEveryChargerBelongsToAStation() {
        assertEquals(stations.size, stations.map { it.id }.toSet().size)
        assertEquals(chargers.size, chargers.map { it.id }.toSet().size)
        val stationIds = stations.map { it.id }.toSet()
        assertTrue(chargers.all { it.stationId in stationIds })
        assertTrue(stations.all { s -> chargers.any { it.stationId == s.id } })
    }

    @Test
    fun allStations_areWithinTheDemoArea() {
        stations.forEach {
            assertTrue(it.name, LocationProvider.isInDemoArea(LatLng(it.latitude, it.longitude)))
        }
        // The original 18 Klang Valley stations keep ids 1..18
        assertEquals("VoltHub KL Sentral", stations.first { it.id == 1L }.name)
        assertTrue(stations.take(18).all { GeoMath.distanceKm(LocationProvider.demoLocation, LatLng(it.latitude, it.longitude)) < 60 })
    }

    @Test
    fun highwayStations_haveFastChargingAndPitStops() {
        val highway = stations.filter { it.address.contains("Expressway") || it.address.contains("Highway") }
        assertTrue(highway.size >= 15)
        highway.forEach { s ->
            assertTrue(s.name, chargers.any { it.stationId == s.id && it.connector.isDc && it.powerKw >= 60 })
            assertTrue(s.name, s.nearbyPlaces.isNotEmpty() && "Restroom" in s.facilities)
            assertEquals(s.name, null, s.opensAtMinute) // open 24 hours
        }
    }

    @Test
    fun everyConnectorType_andLevel_isRepresented() {
        val levels = chargers.map { ChargingLevel.of(it.connector, it.powerKw) }.toSet()
        assertEquals(ChargingLevel.entries.toSet(), levels)
        assertEquals(com.example.evcarui.settings.ChargingConnector.entries.toSet(), chargers.map { it.connector }.toSet())
    }

    @Test
    fun simulator_onlyQueuesWhenNothingIsFree_andFinishTimesAreInTheFuture() {
        val random = Random(42)
        val byStation = chargers.groupBy { it.stationId }
        repeat(50) {
            stations.forEach { station ->
                val (s, cs) = AvailabilitySimulator.simulate(station, byStation.getValue(station.id), now, random)
                if (cs.any { it.status == ChargerStatus.AVAILABLE }) assertEquals(0, s.queueLength)
                cs.filter { it.status == ChargerStatus.OCCUPIED }
                    .forEach { assertTrue(it.occupiedUntilMillis!! > now) }
                cs.filter { it.status != ChargerStatus.OCCUPIED }
                    .forEach { assertEquals(null, it.occupiedUntilMillis) }
                assertEquals(now, s.availabilityUpdatedAt)
            }
        }
    }
}
