package com.example.evcarui

/**
 * Activity record as shown in the Activity Logs list.
 *
 * This is the UI model; the stored form is [com.example.evcarui.data.ActivityLogEntity].
 * [activityTime] is already formatted for display.
 */
data class ActivityLog(
    val id: Long = 0,
    val icon: String,
    val activityName: String,
    val activityTime: String,
    val activityStatus: String
)
