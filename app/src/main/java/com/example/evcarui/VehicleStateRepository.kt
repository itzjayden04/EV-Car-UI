package com.example.evcarui

import android.content.Context
import androidx.core.content.edit
import com.example.evcarui.charging.DemoVehicle

/**
 * Remembers the dashboard control states (engine, trunk, alarm, lock) so the
 * buttons match the activity log after rotating the phone or restarting the app,
 * and the battery level, which charging sessions update.
 */
class VehicleStateRepository(context: Context) {

    private val preferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    var engineOn: Boolean
        get() = preferences.getBoolean(KEY_ENGINE_ON, false)
        set(value) = preferences.edit { putBoolean(KEY_ENGINE_ON, value) }

    var trunkOpen: Boolean
        get() = preferences.getBoolean(KEY_TRUNK_OPEN, false)
        set(value) = preferences.edit { putBoolean(KEY_TRUNK_OPEN, value) }

    var alarmOn: Boolean
        get() = preferences.getBoolean(KEY_ALARM_ON, false)
        set(value) = preferences.edit { putBoolean(KEY_ALARM_ON, value) }

    var vehicleLocked: Boolean
        get() = preferences.getBoolean(KEY_VEHICLE_LOCKED, false)
        set(value) = preferences.edit { putBoolean(KEY_VEHICLE_LOCKED, value) }

    /** Battery state of charge, 0–100 %. */
    var batteryPercent: Double
        get() = preferences.getFloat(KEY_BATTERY_PERCENT, DemoVehicle.DEFAULT_BATTERY_PERCENT.toFloat()).toDouble()
        set(value) = preferences.edit { putFloat(KEY_BATTERY_PERCENT, value.coerceIn(0.0, 100.0).toFloat()) }

    /** Estimated driving range for the current battery level. */
    val rangeKm: Double
        get() = DemoVehicle.FULL_RANGE_KM * batteryPercent / 100.0

    companion object {
        private const val KEY_BATTERY_PERCENT = "battery_percent"
        private const val PREF_NAME = "EV_CAR_VEHICLE_STATE"
        private const val KEY_ENGINE_ON = "engine_on"
        private const val KEY_TRUNK_OPEN = "trunk_open"
        private const val KEY_ALARM_ON = "alarm_on"
        private const val KEY_VEHICLE_LOCKED = "vehicle_locked"
    }
}
