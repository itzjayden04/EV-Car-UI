package com.example.evcarui.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class LegacyActivityLogMigrationTest {

    private val english = Locale.ENGLISH

    private fun millis(text: String): Long =
        SimpleDateFormat(LegacyActivityLogMigration.LEGACY_TIME_PATTERN, english).parse(text)!!.time

    private fun log(time: String, name: String = "Vehicle locked") =
        LegacyActivityLog(icon = "🔒", activityName = name, activityTime = time, activityStatus = "Locked")

    @Test
    fun parsesTheFormatTheOldRepositoryWrote() {
        assertEquals(millis("08 Dec 2026, 09:15 AM"),
            LegacyActivityLogMigration.parseLegacyTime("08 Dec 2026, 09:15 AM", english))
    }

    @Test
    fun fallsBackToEnglish_whenDeviceLanguageChanged() {
        // Written in English, read on a device now set to German
        assertEquals(millis("08 Dec 2026, 09:15 PM"),
            LegacyActivityLogMigration.parseLegacyTime("08 Dec 2026, 09:15 PM", Locale.GERMANY))
    }

    @Test
    fun returnsNull_forUnreadableText() {
        assertNull(LegacyActivityLogMigration.parseLegacyTime("", english))
        assertNull(LegacyActivityLogMigration.parseLegacyTime("yesterday", english))
    }

    @Test
    fun toEntities_returnsOldestFirst_andKeepsEveryField() {
        val newestFirst = listOf(
            log("08 Dec 2026, 10:00 AM", "Newest"),
            log("08 Dec 2026, 09:00 AM", "Oldest")
        )

        val entities = LegacyActivityLogMigration.toEntities(newestFirst, fallbackMillis = 0L, deviceLocale = english)

        assertEquals(listOf("Oldest", "Newest"), entities.map { it.activityName })
        assertEquals(millis("08 Dec 2026, 09:00 AM"), entities[0].timestampMillis)
        assertEquals("🔒", entities[0].icon)
        assertEquals("Locked", entities[0].activityStatus)
        assertEquals(0L, entities[0].id) // Room assigns ids on insert
    }

    @Test
    fun unreadableRecord_isKept_andBorrowsItsOlderNeighboursTime() {
        val newestFirst = listOf(
            log("08 Dec 2026, 11:00 AM", "C"),
            log("garbled", "B"),
            log("08 Dec 2026, 09:00 AM", "A")
        )

        val entities = LegacyActivityLogMigration.toEntities(newestFirst, fallbackMillis = 0L, deviceLocale = english)

        assertEquals(listOf("A", "B", "C"), entities.map { it.activityName })
        assertEquals(millis("08 Dec 2026, 09:00 AM"), entities[1].timestampMillis)
    }

    @Test
    fun unreadableOldestRecord_borrowsNearestNewerTime() {
        val newestFirst = listOf(log("08 Dec 2026, 11:00 AM", "B"), log("???", "A"))

        val entities = LegacyActivityLogMigration.toEntities(newestFirst, fallbackMillis = 0L, deviceLocale = english)

        assertEquals(millis("08 Dec 2026, 11:00 AM"), entities[0].timestampMillis)
    }

    @Test
    fun noReadableRecords_useFallbackTime() {
        val entities = LegacyActivityLogMigration.toEntities(
            listOf(log("x"), log("y")), fallbackMillis = 42L, deviceLocale = english
        )
        assertEquals(listOf(42L, 42L), entities.map { it.timestampMillis })
    }
}
