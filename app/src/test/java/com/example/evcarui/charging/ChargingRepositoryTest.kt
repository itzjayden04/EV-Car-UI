package com.example.evcarui.charging

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.evcarui.data.EVCarDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/** Repository against a real (Robolectric) SQLite database. */
@RunWith(RobolectricTestRunner::class)
class ChargingRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        // Reset singletons so the next test starts with a fresh database
        ChargingRepository::class.java.getDeclaredField("seedChecked").apply {
            isAccessible = true
            setBoolean(ChargingRepository, false)
        }
        EVCarDatabase::class.java.getDeclaredField("instance").apply {
            isAccessible = true
            (get(null) as EVCarDatabase?)?.close()
            set(null, null)
        }
    }

    @Test
    fun firstUse_seedsAllDemoStationsWithChargers() = runBlocking {
        val stations = ChargingRepository.observeStations(context).first()
        assertEquals(DemoStations.stations(0).size, stations.size)
        assertEquals(DemoStations.chargers().size, stations.sumOf { it.chargers.size })
    }

    @Test
    fun seeding_happensOnlyOnce() = runBlocking {
        ChargingRepository.observeStations(context).first()
        // Force the "already seeded?" check to run again
        ChargingRepository::class.java.getDeclaredField("seedChecked").apply {
            isAccessible = true
            setBoolean(ChargingRepository, false)
        }
        val stations = ChargingRepository.observeStations(context).first()
        assertEquals(DemoStations.stations(0).size, stations.size)
    }

    @Test
    fun refresh_updatesTimestampAndKeepsEveryCharger() = runBlocking {
        ChargingRepository.observeStations(context).first()
        val later = System.currentTimeMillis() + 3_600_000
        ChargingRepository.refreshAvailability(context, now = later, random = Random(7))

        val stations = ChargingRepository.observeStations(context).first()
        assertTrue(stations.all { it.station.availabilityUpdatedAt == later })
        assertEquals(DemoStations.chargers().size, stations.sumOf { it.chargers.size })
    }

    @Test
    fun refreshIfStale_onlyRefreshesOldData() = runBlocking {
        ChargingRepository.observeStations(context).first()
        val seededAt = ChargingRepository.observeStations(context).first().first().station.availabilityUpdatedAt

        ChargingRepository.refreshIfStale(context, now = seededAt + 60_000) // 1 minute: fresh
        assertEquals(seededAt, ChargingRepository.observeStations(context).first().first().station.availabilityUpdatedAt)

        val stale = seededAt + ChargingRepository.STALE_AFTER_MILLIS
        ChargingRepository.refreshIfStale(context, now = stale)
        assertEquals(stale, ChargingRepository.observeStations(context).first().first().station.availabilityUpdatedAt)
    }

    @Test
    fun observeStation_returnsOneStation_orNull() = runBlocking {
        assertNotNull(ChargingRepository.observeStation(context, 1L).first())
        assertNull(ChargingRepository.observeStation(context, 9_999L).first())
    }
}
