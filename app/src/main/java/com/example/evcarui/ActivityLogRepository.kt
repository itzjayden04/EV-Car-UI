package com.example.evcarui

import android.content.Context
import androidx.room.withTransaction
import com.example.evcarui.data.ActivityLogDao
import com.example.evcarui.data.ActivityLogEntity
import com.example.evcarui.data.EVCarDatabase
import com.example.evcarui.data.LegacyActivityLog
import com.example.evcarui.data.LegacyActivityLogMigration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Single access point for activity records, stored in Room (SQLite).
 *
 * Earlier versions kept the records as JSON in SharedPreferences. The first time
 * the repository is used it copies those records into Room and only then removes
 * the old copy, so existing users keep their history.
 *
 * All functions are main-safe: Room runs its queries on a background thread.
 */
object ActivityLogRepository {

    // Old SharedPreferences storage (read only for the one-time migration)
    private const val LEGACY_PREF_NAME = "EV_CAR_ACTIVITY_LOGS"
    private const val LEGACY_KEY_ACTIVITY_LOGS = "activity_logs"

    private const val DISPLAY_TIME_PATTERN = "dd MMM yyyy, hh:mm a"

    private val migrationMutex = Mutex()

    @Volatile
    private var legacyMigrationChecked = false

    /** Saves a new activity record with the current time. */
    suspend fun addLog(
        context: Context,
        icon: String,
        activityName: String,
        activityStatus: String
    ) {
        dao(context).insert(
            ActivityLogEntity(
                icon = icon,
                activityName = activityName,
                activityStatus = activityStatus,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    /**
     * All records, newest first, formatted for display.
     * Emits again automatically whenever records are added or cleared.
     */
    fun observeLogs(context: Context): Flow<List<ActivityLog>> = flow {
        emitAll(dao(context).observeAll())
    }.map { entities ->
        val formatter = SimpleDateFormat(DISPLAY_TIME_PATTERN, Locale.getDefault())
        entities.map { entity ->
            ActivityLog(
                id = entity.id,
                icon = entity.icon,
                activityName = entity.activityName,
                activityTime = formatter.format(Date(entity.timestampMillis)),
                activityStatus = entity.activityStatus
            )
        }
    }

    /** Deletes every activity record. Returns the number of records removed. */
    suspend fun clearLogs(context: Context): Int = dao(context).deleteAll()

    // ---------------------------------------------------------------------
    // Internal helpers
    // ---------------------------------------------------------------------

    /** Returns the DAO, making sure legacy records have been migrated first. */
    private suspend fun dao(context: Context): ActivityLogDao {
        val database = EVCarDatabase.getInstance(context)
        migrateLegacyLogsIfNeeded(context.applicationContext, database)
        return database.activityLogDao()
    }

    /**
     * Copies records from the old SharedPreferences JSON into Room, once.
     *
     * Order of operations protects the data: records are inserted inside a
     * transaction, and the old JSON is removed only after that succeeds. If the
     * app is killed in between, the worst case is a duplicate copy, never a loss.
     */
    private suspend fun migrateLegacyLogsIfNeeded(context: Context, database: EVCarDatabase) {
        if (legacyMigrationChecked) return

        migrationMutex.withLock {
            if (legacyMigrationChecked) return

            val preferences = context.getSharedPreferences(LEGACY_PREF_NAME, Context.MODE_PRIVATE)
            val json = preferences.getString(LEGACY_KEY_ACTIVITY_LOGS, null)

            if (json != null) {
                val legacyLogs = parseLegacyJson(json)
                if (legacyLogs != null) {
                    val entities = LegacyActivityLogMigration.toEntities(
                        legacyNewestFirst = legacyLogs,
                        fallbackMillis = System.currentTimeMillis()
                    )
                    database.withTransaction {
                        database.activityLogDao().insertAll(entities)
                    }
                }
                // Remove the old copy (also discards JSON that was already unreadable
                // before this update, which the old code silently ignored too).
                preferences.edit().remove(LEGACY_KEY_ACTIVITY_LOGS).commit()
            }

            legacyMigrationChecked = true
        }
    }

    /** Reads the old JSON format. Returns null if the JSON is corrupt. */
    private fun parseLegacyJson(json: String): List<LegacyActivityLog>? = try {
        val array = JSONArray(json)
        List(array.length()) { i ->
            val item = array.getJSONObject(i)
            LegacyActivityLog(
                icon = item.optString("icon"),
                activityName = item.optString("activityName"),
                activityTime = item.optString("activityTime"),
                activityStatus = item.optString("activityStatus")
            )
        }
    } catch (e: Exception) {
        null
    }
}
