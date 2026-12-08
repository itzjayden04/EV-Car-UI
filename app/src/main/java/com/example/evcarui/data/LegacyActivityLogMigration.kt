package com.example.evcarui.data

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * One activity record as the old SharedPreferences (JSON) storage kept it.
 * The time was saved as display text, e.g. "08 Dec 2026, 09:15 AM".
 */
data class LegacyActivityLog(
    val icon: String,
    val activityName: String,
    val activityTime: String,
    val activityStatus: String
)

/**
 * Converts legacy SharedPreferences records into Room entities.
 *
 * Kept free of Android APIs so it can be unit-tested on the JVM.
 */
object LegacyActivityLogMigration {

    /** The exact pattern the old ActivityLogRepository used when saving. */
    const val LEGACY_TIME_PATTERN = "dd MMM yyyy, hh:mm a"

    /**
     * Parses a legacy time string. The old code formatted with the device locale,
     * so that is tried first; English is the fallback for when the device
     * language has changed since the record was written. Returns null if the
     * text cannot be understood.
     */
    fun parseLegacyTime(text: String, deviceLocale: Locale = Locale.getDefault()): Long? {
        val locales = linkedSetOf(deviceLocale, Locale.ENGLISH, Locale.US)
        for (locale in locales) {
            val format = SimpleDateFormat(LEGACY_TIME_PATTERN, locale).apply { isLenient = false }
            try {
                return format.parse(text.trim())?.time
            } catch (_: ParseException) {
                // Try the next locale
            }
        }
        return null
    }

    /**
     * Converts legacy records (stored newest first) into entities.
     *
     * The result is ordered oldest first, so Room assigns increasing ids and the
     * "timestamp DESC, id DESC" ordering keeps the original order even when two
     * records share the same minute.
     *
     * A record whose time cannot be parsed is kept, not dropped: it borrows the
     * time of its nearest older neighbour (or nearest newer one, or [fallbackMillis]
     * if no record could be parsed), which keeps it in the right place in the list.
     */
    fun toEntities(
        legacyNewestFirst: List<LegacyActivityLog>,
        fallbackMillis: Long,
        deviceLocale: Locale = Locale.getDefault()
    ): List<ActivityLogEntity> {
        val oldestFirst = legacyNewestFirst.asReversed()
        val parsed: List<Long?> = oldestFirst.map { parseLegacyTime(it.activityTime, deviceLocale) }

        val resolved = LongArray(oldestFirst.size)
        var lastKnown: Long? = null
        for (i in oldestFirst.indices) {
            val value = parsed[i]
                ?: lastKnown
                ?: parsed.drop(i + 1).firstOrNull { it != null }
                ?: fallbackMillis
            resolved[i] = value
            lastKnown = value
        }

        return oldestFirst.mapIndexed { i, log ->
            ActivityLogEntity(
                icon = log.icon,
                activityName = log.activityName,
                activityStatus = log.activityStatus,
                timestampMillis = resolved[i]
            )
        }
    }
}
