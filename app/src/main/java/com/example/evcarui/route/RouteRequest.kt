package com.example.evcarui.route

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.example.evcarui.VehicleStateRepository
import com.example.evcarui.vehicle.VehicleCatalog
import com.example.evcarui.vehicle.VehicleModel

/** Everything the user chose on the planner screen. A null [from] means "current location". */
data class RouteRequest(
    val from: Place?,
    val to: Place,
    val vehicleId: String,
    val batteryPercent: Int,
    val reservePercent: Int,
    val pitStops: Set<PitStopType>
) {
    val vehicle: VehicleModel get() = VehicleCatalog.byId(vehicleId)

    fun options() = PlanOptions(
        startPercent = batteryPercent.toDouble(),
        reservePercent = reservePercent.toDouble(),
        pitStops = pitStops
    )

    fun putInto(intent: Intent): Intent = intent.apply {
        from?.let { putPlace("from", it) }
        putPlace("to", to)
        putExtra("vehicle", vehicleId)
        putExtra("battery", batteryPercent)
        putExtra("reserve", reservePercent)
        putExtra("pit_stops", pitStops.map { it.name }.toTypedArray())
    }

    companion object {
        fun from(intent: Intent): RouteRequest? {
            val to = intent.getPlace("to") ?: return null
            return RouteRequest(
                from = intent.getPlace("from"),
                to = to,
                vehicleId = intent.getStringExtra("vehicle") ?: VehicleCatalog.default.id,
                batteryPercent = intent.getIntExtra("battery", 80),
                reservePercent = intent.getIntExtra("reserve", 10),
                pitStops = intent.getStringArrayExtra("pit_stops").orEmpty()
                    .mapNotNull { name -> PitStopType.entries.firstOrNull { it.name == name } }.toSet()
            )
        }

        private fun Intent.putPlace(key: String, place: Place) {
            putExtra("${key}_name", place.name)
            putExtra("${key}_detail", place.detail)
            putExtra("${key}_lat", place.latitude)
            putExtra("${key}_lng", place.longitude)
        }

        private fun Intent.getPlace(key: String): Place? {
            val name = getStringExtra("${key}_name") ?: return null
            return Place(
                name, getStringExtra("${key}_detail").orEmpty(),
                getDoubleExtra("${key}_lat", 0.0), getDoubleExtra("${key}_lng", 0.0)
            )
        }
    }
}

/** Remembers the planner's simple choices between visits (SharedPreferences). */
class RoutePreferences(context: Context) {

    private val preferences = context.getSharedPreferences("route_planner", Context.MODE_PRIVATE)
    private val vehicleState = VehicleStateRepository(context)

    var vehicleId: String
        get() = VehicleCatalog.byId(preferences.getString(KEY_VEHICLE, null)).id
        set(value) = preferences.edit { putString(KEY_VEHICLE, value) }

    var reservePercent: Int
        get() = preferences.getInt(KEY_RESERVE, 10)
        set(value) = preferences.edit { putInt(KEY_RESERVE, value) }

    var pitStops: Set<PitStopType>
        get() = preferences.getStringSet(KEY_PIT_STOPS, emptySet()).orEmpty()
            .mapNotNull { name -> PitStopType.entries.firstOrNull { it.name == name } }.toSet()
        set(value) = preferences.edit { putStringSet(KEY_PIT_STOPS, value.map { it.name }.toSet()) }

    /** Battery for another car than the dashboard's, as last entered. */
    var otherVehicleBattery: Int
        get() = preferences.getInt(KEY_OTHER_BATTERY, 80)
        set(value) = preferences.edit { putInt(KEY_OTHER_BATTERY, value) }

    /** The dashboard's car starts from its real battery level; other cars from the last value. */
    fun batteryFor(vehicleId: String): Int =
        if (vehicleId == VehicleCatalog.default.id) {
            kotlin.math.floor(vehicleState.batteryPercent).toInt().coerceIn(1, 100)
        } else {
            otherVehicleBattery
        }

    private companion object {
        const val KEY_VEHICLE = "vehicle_id"
        const val KEY_RESERVE = "reserve_percent"
        const val KEY_PIT_STOPS = "pit_stops"
        const val KEY_OTHER_BATTERY = "other_vehicle_battery"
    }
}
