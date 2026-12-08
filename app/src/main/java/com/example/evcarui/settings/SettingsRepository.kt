package com.example.evcarui.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit

/**
 * Application preferences, stored in SharedPreferences.
 *
 * Every setter saves immediately, so preferences survive an app restart
 * without a separate "Save" button.
 */
class SettingsRepository(context: Context) {

    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    var darkModeEnabled: Boolean
        get() = preferences.getBoolean(KEY_DARK_MODE, false)
        set(value) = preferences.edit { putBoolean(KEY_DARK_MODE, value) }

    var distanceUnit: DistanceUnit
        get() = readEnum(KEY_DISTANCE_UNIT, DistanceUnit.KM)
        set(value) = preferences.edit { putString(KEY_DISTANCE_UNIT, value.name) }

    var temperatureUnit: TemperatureUnit
        get() = readEnum(KEY_TEMPERATURE_UNIT, TemperatureUnit.CELSIUS)
        set(value) = preferences.edit { putString(KEY_TEMPERATURE_UNIT, value.name) }

    var pressureUnit: PressureUnit
        get() = readEnum(KEY_PRESSURE_UNIT, PressureUnit.BAR)
        set(value) = preferences.edit { putString(KEY_PRESSURE_UNIT, value.name) }

    var notificationsEnabled: Boolean
        get() = preferences.getBoolean(KEY_NOTIFICATIONS, true)
        set(value) = preferences.edit { putBoolean(KEY_NOTIFICATIONS, value) }

    var preferredConnector: ChargingConnector
        get() = readEnum(KEY_CONNECTOR, ChargingConnector.CCS)
        set(value) = preferences.edit { putString(KEY_CONNECTOR, value.name) }

    /** Id of the vehicle chosen by the user (used once the vehicle list exists). */
    var selectedVehicleId: Long?
        get() = if (preferences.contains(KEY_SELECTED_VEHICLE))
            preferences.getLong(KEY_SELECTED_VEHICLE, 0L) else null
        set(value) = preferences.edit {
            if (value == null) remove(KEY_SELECTED_VEHICLE) else putLong(KEY_SELECTED_VEHICLE, value)
        }

    /** Whether the first-launch setup has been completed. */
    var onboardingCompleted: Boolean
        get() = preferences.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        set(value) = preferences.edit { putBoolean(KEY_ONBOARDING_COMPLETED, value) }

    /** Applies the saved theme to the whole app. Recreates visible activities if it changes. */
    fun applyTheme() {
        AppCompatDelegate.setDefaultNightMode(
            if (darkModeEnabled) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    /** Reads an enum stored by name, falling back to [default] if missing or unknown. */
    private inline fun <reified T : Enum<T>> readEnum(key: String, default: T): T {
        val name = preferences.getString(key, null) ?: return default
        return enumValues<T>().firstOrNull { it.name == name } ?: default
    }

    companion object {
        private const val PREF_NAME = "EV_CAR_SETTINGS"

        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_DISTANCE_UNIT = "distance_unit"
        private const val KEY_TEMPERATURE_UNIT = "temperature_unit"
        private const val KEY_PRESSURE_UNIT = "pressure_unit"
        private const val KEY_NOTIFICATIONS = "notifications_enabled"
        private const val KEY_CONNECTOR = "preferred_connector"
        private const val KEY_SELECTED_VEHICLE = "selected_vehicle_id"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    }
}
