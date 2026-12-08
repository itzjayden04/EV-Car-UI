package com.example.evcarui.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Checks that users upgrading from an older app version keep their data.
 * Uses the schemas exported to app/schemas/.
 */
@RunWith(RobolectricTestRunner::class)
class DatabaseMigrationTest {

    private val testDb = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        EVCarDatabase::class.java
    )

    @Test
    fun migrate1To2_keepsActivityLogs_andAddsChargingTables() {
        // Version 1 database containing one activity log
        helper.createDatabase(testDb, 1).use { db ->
            db.execSQL(
                "INSERT INTO activity_logs (icon, activity_name, activity_status, timestamp_millis) " +
                    "VALUES ('🔒', 'Vehicle locked', 'Locked', 1796700000000)"
            )
        }

        // Upgrade and let Room verify the result matches schema 2 exactly
        val db = helper.runMigrationsAndValidate(testDb, 2, true)

        db.query("SELECT activity_name, timestamp_millis FROM activity_logs").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals("Vehicle locked", cursor.getString(0))
            assertEquals(1796700000000L, cursor.getLong(1))
        }

        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('charging_stations','chargers')")
            .use { cursor -> assertEquals(2, cursor.count) }

        db.query("SELECT COUNT(*) FROM charging_stations").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0)) // demo data is added later, by the repository
        }
        db.close()
    }
}
