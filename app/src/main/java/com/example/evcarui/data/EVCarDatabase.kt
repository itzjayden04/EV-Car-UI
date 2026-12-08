package com.example.evcarui.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The application's single Room (SQLite) database.
 *
 * New tables (vehicles, charging stations, sessions, routes...) are added to
 * [entities] as their features are built. Each schema change must bump [version]
 * and ship a Migration (or an AutoMigration) so existing users keep their data;
 * exported schemas are written to app/schemas/ for that purpose.
 */
@Database(
    entities = [ActivityLogEntity::class],
    version = 1,
    exportSchema = true
)
abstract class EVCarDatabase : RoomDatabase() {

    abstract fun activityLogDao(): ActivityLogDao

    companion object {
        private const val DATABASE_NAME = "ev_car.db"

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
