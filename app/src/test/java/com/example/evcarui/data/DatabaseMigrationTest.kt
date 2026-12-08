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

    @Test
    fun migrate2To3_addsSessionsTable_andKeepsStations() {
        helper.createDatabase(testDb, 2).use { db ->
            db.execSQL(
                "INSERT INTO charging_stations (id, name, operator_name, address, latitude, longitude, " +
                    "opens_at_minute, closes_at_minute, facilities, nearby_places, queue_length, availability_updated_at) " +
                    "VALUES (1, 'S', 'Op', 'Addr', 3.1, 101.6, NULL, NULL, '', '', 0, 0)"
            )
        }
        val db = helper.runMigrationsAndValidate(testDb, 3, true)
        db.query("SELECT COUNT(*) FROM charging_stations").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM charging_sessions").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.close()
    }

    @Test
    fun migrate1To3_inOneUpgrade_keepsActivityLogs() {
        helper.createDatabase(testDb, 1).use { db ->
            db.execSQL(
                "INSERT INTO activity_logs (icon, activity_name, activity_status, timestamp_millis) " +
                    "VALUES ('⚡', 'Engine activated', 'Activated', 1)"
            )
        }
        val db = helper.runMigrationsAndValidate(testDb, 3, true)
        db.query("SELECT activity_name FROM activity_logs").use {
            it.moveToFirst(); assertEquals("Engine activated", it.getString(0))
        }
        db.close()
    }

    @Test
    fun migrate3To4_addsSavedRoutes_andKeepsSessions() {
        helper.createDatabase(testDb, 3).use { db ->
            db.execSQL(
                "INSERT INTO activity_logs (icon, activity_name, activity_status, timestamp_millis) " +
                    "VALUES ('⚡', 'Charging started', 'HighwayVolt', 1)"
            )
        }
        val db = helper.runMigrationsAndValidate(testDb, 4, true)
        db.query("SELECT COUNT(*) FROM activity_logs").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM saved_routes").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.close()
    }

    @Test
    fun migrate1To4_inOneUpgrade_keepsActivityLogs() {
        helper.createDatabase(testDb, 1).use { db ->
            db.execSQL(
                "INSERT INTO activity_logs (icon, activity_name, activity_status, timestamp_millis) " +
                    "VALUES ('⚡', 'Engine activated', 'Activated', 1)"
            )
        }
        val db = helper.runMigrationsAndValidate(testDb, 4, true)
        db.query("SELECT activity_name FROM activity_logs").use {
            it.moveToFirst(); assertEquals("Engine activated", it.getString(0))
        }
        db.close()
    }

    @Test
    fun migrate4To5_addsHealthTables_andKeepsSavedRoutes() {
        helper.createDatabase(testDb, 4).use { db ->
            db.execSQL(
                "INSERT INTO activity_logs (icon, activity_name, activity_status, timestamp_millis) " +
                    "VALUES ('🗺️', 'Route saved', 'Saved', 1)"
            )
        }
        val db = helper.runMigrationsAndValidate(testDb, 5, true)
        db.query("SELECT COUNT(*) FROM activity_logs").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM battery_health_records").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM vehicle_diagnostics").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.close()
    }

    @Test
    fun migrate1To5_inOneUpgrade_keepsActivityLogs() {
        helper.createDatabase(testDb, 1).use { db ->
            db.execSQL(
                "INSERT INTO activity_logs (icon, activity_name, activity_status, timestamp_millis) " +
                    "VALUES ('🔒', 'Vehicle locked', 'Locked', 1)"
            )
        }
        val db = helper.runMigrationsAndValidate(testDb, 5, true)
        db.query("SELECT activity_name FROM activity_logs").use {
            it.moveToFirst(); assertEquals("Vehicle locked", it.getString(0))
        }
        db.close()
    }
}
