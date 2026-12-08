package com.example.evcarui.health

import android.content.Context
import androidx.core.content.edit

/**
 * The car's current readings that are not records: odometer, tyre sensors, service
 * dates and the last scan (SharedPreferences, like the dashboard's vehicle state).
 */
class VehicleHealthState(context: Context) {

    private val preferences = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    var seeded: Boolean
        get() = preferences.getBoolean(KEY_SEEDED, false)
        set(value) = preferences.edit { putBoolean(KEY_SEEDED, value) }

    var purchasedAt: Long
        get() = preferences.getLong(KEY_PURCHASED_AT, 0L)
        set(value) = preferences.edit { putLong(KEY_PURCHASED_AT, value) }

    var odometerKm: Double
        get() = preferences.getFloat(KEY_ODOMETER, 0f).toDouble()
        set(value) = preferences.edit { putFloat(KEY_ODOMETER, value.toFloat()) }

    var lastScanAt: Long
        get() = preferences.getLong(KEY_LAST_SCAN, 0L)
        set(value) = preferences.edit { putLong(KEY_LAST_SCAN, value) }

    var cabinFilterReplacedAt: Long
        get() = preferences.getLong(KEY_FILTER_AT, 0L)
        set(value) = preferences.edit { putLong(KEY_FILTER_AT, value) }

    var cabinFilterReplacedKm: Double
        get() = preferences.getFloat(KEY_FILTER_KM, 0f).toDouble()
        set(value) = preferences.edit { putFloat(KEY_FILTER_KM, value.toFloat()) }

    var lastFullChargeAt: Long?
        get() = if (preferences.contains(KEY_FULL_CHARGE)) preferences.getLong(KEY_FULL_CHARGE, 0L) else null
        set(value) = preferences.edit {
            if (value == null) remove(KEY_FULL_CHARGE) else putLong(KEY_FULL_CHARGE, value)
        }

    var tyres: List<TyreReading>
        get() = TyrePosition.entries.map { position ->
            TyreReading(
                position,
                preferences.getFloat("tyre_${position.name}_bar", HealthRules.RECOMMENDED_BAR.toFloat()).toDouble(),
                preferences.getFloat("tyre_${position.name}_c", PARKED_TYRE_C.toFloat()).toDouble()
            )
        }
        set(value) = preferences.edit {
            value.forEach { tyre ->
                putFloat("tyre_${tyre.position.name}_bar", tyre.pressureBar.toFloat())
                putFloat("tyre_${tyre.position.name}_c", tyre.temperatureC.toFloat())
            }
        }

    companion object {
        const val PARKED_TYRE_C = 30.0
        private const val PREF_NAME = "EV_CAR_VEHICLE_HEALTH"
        private const val KEY_SEEDED = "seeded"
        private const val KEY_PURCHASED_AT = "purchased_at"
        private const val KEY_ODOMETER = "odometer_km"
        private const val KEY_LAST_SCAN = "last_scan_at"
        private const val KEY_FILTER_AT = "cabin_filter_replaced_at"
        private const val KEY_FILTER_KM = "cabin_filter_replaced_km"
        private const val KEY_FULL_CHARGE = "last_full_charge_at"
    }
}
