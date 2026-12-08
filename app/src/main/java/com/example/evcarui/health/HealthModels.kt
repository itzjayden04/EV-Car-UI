package com.example.evcarui.health

/** The car's main systems, as grouped on the health dashboard. */
enum class VehicleSystem(val icon: String) {
    BATTERY("🔋"),
    DRIVE_MOTOR("⚙️"),
    CHARGING("🔌"),
    TYRES("⭕"),
    BRAKES("🛑"),
    CLIMATE("❄️"),
    BODY_12V("🚗")
}

enum class FaultSeverity {
    /** Recorded for information; nothing to do. */
    INFO,

    /** Needs attention soon (e.g. a low tyre). */
    WARNING,

    /** Stop and get help. */
    CRITICAL
}

enum class FaultStatus { ACTIVE, CLEARED }

/** What the user can do about a fault from the app. */
enum class FaultAction {
    /** Inflate the tyres to the recommended pressure (simulated). */
    INFLATE_TYRES,

    /** Confirm that a service item was done, e.g. a new cabin filter. */
    MARK_SERVICED,

    /** Clear a stored code that needs no repair. */
    CLEAR_CODE,

    /** Charge to 100 % (opens the charging-station finder). */
    FIND_CHARGER
}

enum class TyrePosition { FRONT_LEFT, FRONT_RIGHT, REAR_LEFT, REAR_RIGHT }

/** One tyre's sensor reading (TPMS). */
data class TyreReading(val position: TyrePosition, val pressureBar: Double, val temperatureC: Double)

enum class TyreStatus { OK, LOW, VERY_LOW, HIGH }

/** Battery measurements read from the battery management system (demo values). */
data class BatteryDiagnostics(
    val chemistry: String,
    val cellsInSeries: Int,
    val packVoltage: Double,
    val cellMinVolts: Double,
    val cellMaxVolts: Double,
    val packTemperatureC: Double,
    val cellTemperatureSpreadC: Double,
    val insulationMegaohms: Double,
    val twelveVoltVolts: Double
) {
    /** Difference between the highest and lowest cell, in millivolts. */
    val cellSpreadMillivolts: Double get() = (cellMaxVolts - cellMinVolts) * 1000.0
}

/** Overall result shown at the top of the health dashboard. */
enum class OverallHealth { GOOD, ATTENTION, SERVICE }
