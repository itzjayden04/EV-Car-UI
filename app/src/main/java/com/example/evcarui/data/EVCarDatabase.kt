package com.example.evcarui.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The application's single Room (SQLite) database.
 *
 * New tables are added to [entities] as their features are built. Each schema
 * change bumps [version] and ships a migration so existing users keep their data;
 * exported schemas in app/schemas/ let Room generate and test those migrations.
 *
 * Version history:
 * 1. activity_logs
 * 2. + charging_stations, chargers (Phase 3a)
 * 3. + charging_sessions (Phase 3b)
 * 4. + saved_routes (Phase 4b)
 * 5. + battery_health_records, vehicle_diagnostics (Phase 5a)
 */
@Database(
    entities = [
        ActivityLogEntity::class,
        ChargingStationEntity::class,
        ChargerEntity::class,
        ChargingSessionEntity::class,
        SavedRouteEntity::class,
        BatteryHealthRecordEntity::class,
        VehicleDiagnosticEntity::class
    ],
    version = 5,
    exportSchema = true,
    autoMigrations = [
        // Only new tables were added, so Room can generate this migration itself
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5)
    ]
)
@TypeConverters(Converters::class)
abstract class EVCarDatabase : RoomDatabase() {

    abstract fun activityLogDao(): ActivityLogDao

    abstract fun chargingStationDao(): ChargingStationDao

    abstract fun chargingSessionDao(): ChargingSessionDao

    abstract fun savedRouteDao(): SavedRouteDao

    abstract fun vehicleDiagnosticDao(): VehicleDiagnosticDao

    companion object {
        const val DATABASE_NAME = "ev_car.db"

        @Volatile
        private var instance: EVCarDatabase? = null

        /** Returns the shared database instance, creating it on first use. */
        fun getInstance(context: Context): EVCarDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    EVCarDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
    }
}
