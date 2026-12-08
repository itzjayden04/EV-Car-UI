package com.example.evcarui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.evcarui.data.EVCarDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * End-to-end tests of the Room-backed repository, run on the JVM with Robolectric:
 * a real SQLite database and real SharedPreferences, but no emulator.
 *
 * Each test gets a fresh app (Robolectric resets data), but the repository and
 * database are singletons, so they are reset after each test.
 */
@RunWith(RobolectricTestRunner::class)
class ActivityLogRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        TestHooks.resetSingletons()
    }

    @Test
    fun addLog_thenObserve_returnsNewestFirst() = runBlocking {
        ActivityLogRepository.addLog(context, "⚡", "Engine activated", "Activated")
        ActivityLogRepository.addLog(context, "🔒", "Vehicle locked", "Locked")

        val logs = ActivityLogRepository.observeLogs(context).first()

        assertEquals(listOf("Vehicle locked", "Engine activated"), logs.map { it.activityName })
    }

    @Test
    fun clearLogs_deletesEverything_andReportsCount() = runBlocking {
        ActivityLogRepository.addLog(context, "⚡", "Engine activated", "Activated")
        ActivityLogRepository.addLog(context, "🔔", "Alarm activated", "Activated")

        assertEquals(2, ActivityLogRepository.clearLogs(context))
        assertTrue(ActivityLogRepository.observeLogs(context).first().isEmpty())
    }

    @Test
    fun legacySharedPreferencesLogs_areMigratedIntoRoom_once() = runBlocking {
        val format = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
        val newer = format.format(Date(1_796_700_000_000L))
        val older = format.format(Date(1_796_600_000_000L))

        // Exactly what the old repository wrote: JSON array, newest first
        val legacyJson = JSONArray()
            .put(legacy("🔓", "Vehicle unlocked", newer, "Unlocked"))
            .put(legacy("🔒", "Vehicle locked", older, "Locked"))
            .toString()
        val legacyPrefs = context.getSharedPreferences("EV_CAR_ACTIVITY_LOGS", Context.MODE_PRIVATE)
        legacyPrefs.edit().putString("activity_logs", legacyJson).commit()

        val logs = ActivityLogRepository.observeLogs(context).first()

        // Same records, same order, same displayed times
        assertEquals(listOf("Vehicle unlocked", "Vehicle locked"), logs.map { it.activityName })
        assertEquals(listOf(newer, older), logs.map { it.activityTime })
        assertEquals(listOf("Unlocked", "Locked"), logs.map { it.activityStatus })

        // Old copy removed only after the migration
        assertFalse(legacyPrefs.contains("activity_logs"))

        // Not migrated twice
        TestHooks.resetMigrationFlagOnly()
        assertEquals(2, ActivityLogRepository.observeLogs(context).first().size)
    }

    @Test
    fun corruptLegacyJson_doesNotCrash_andIsDiscarded() = runBlocking {
        val legacyPrefs = context.getSharedPreferences("EV_CAR_ACTIVITY_LOGS", Context.MODE_PRIVATE)
        legacyPrefs.edit().putString("activity_logs", "{not json").commit()

        assertTrue(ActivityLogRepository.observeLogs(context).first().isEmpty())
        assertFalse(legacyPrefs.contains("activity_logs"))
    }

    private fun legacy(icon: String, name: String, time: String, status: String) =
        JSONObject()
            .put("icon", icon)
            .put("activityName", name)
            .put("activityTime", time)
            .put("activityStatus", status)

    /** Resets the private singletons between tests via reflection (test-only). */
    private object TestHooks {
        fun resetMigrationFlagOnly() {
            ActivityLogRepository::class.java.getDeclaredField("legacyMigrationChecked").apply {
                isAccessible = true
                setBoolean(ActivityLogRepository, false)
            }
        }

        fun resetSingletons() {
            resetMigrationFlagOnly()
            val field = EVCarDatabase::class.java.getDeclaredField("instance").apply { isAccessible = true }
            (field.get(null) as EVCarDatabase?)?.close()
            field.set(null, null)
        }
    }
}
