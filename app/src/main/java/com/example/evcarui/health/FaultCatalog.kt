package com.example.evcarui.health

import com.example.evcarui.R

/**
 * The demonstration fault codes the app knows. Codes follow the OBD-II pattern
 * (P = powertrain, C = chassis, B = body, U = network), but these are demo codes,
 * not a real manufacturer's list. Text lives in string resources; the database
 * stores only the code.
 */
object FaultCatalog {

    data class Definition(
        val code: String,
        val system: VehicleSystem,
        val severity: FaultSeverity,
        val title: Int,
        val description: Int,
        val advice: Int,
        val action: FaultAction
    )

    // Tyre pressure low, one code per wheel
    const val TYRE_LOW_FL = "C0750"
    const val TYRE_LOW_FR = "C0755"
    const val TYRE_LOW_RL = "C0760"
    const val TYRE_LOW_RR = "C0765"

    /** A tyre far below the recommended pressure: stop and inflate. */
    const val TYRE_VERY_LOW = "C0775"
    const val CABIN_FILTER_DUE = "B10B0"
    const val TWELVE_VOLT_LOW = "B1A01"
    const val CHARGE_PORT_LATCH = "P1A10"
    const val PACK_HOT_DC = "P0A7E"
    const val LFP_CALIBRATION = "P1B24"

    val all: List<Definition> = listOf(
        tyre(TYRE_LOW_FL, R.string.fault_tyre_low_fl),
        tyre(TYRE_LOW_FR, R.string.fault_tyre_low_fr),
        tyre(TYRE_LOW_RL, R.string.fault_tyre_low_rl),
        tyre(TYRE_LOW_RR, R.string.fault_tyre_low_rr),
        Definition(
            TYRE_VERY_LOW, VehicleSystem.TYRES, FaultSeverity.CRITICAL, R.string.fault_tyre_very_low,
            R.string.fault_tyre_very_low_description, R.string.fault_tyre_very_low_advice, FaultAction.INFLATE_TYRES
        ),
        Definition(
            CABIN_FILTER_DUE, VehicleSystem.CLIMATE, FaultSeverity.WARNING, R.string.fault_cabin_filter,
            R.string.fault_cabin_filter_description, R.string.fault_cabin_filter_advice, FaultAction.MARK_SERVICED
        ),
        Definition(
            LFP_CALIBRATION, VehicleSystem.BATTERY, FaultSeverity.INFO, R.string.fault_lfp_calibration,
            R.string.fault_lfp_calibration_description, R.string.fault_lfp_calibration_advice, FaultAction.FIND_CHARGER
        ),
        Definition(
            TWELVE_VOLT_LOW, VehicleSystem.BODY_12V, FaultSeverity.INFO, R.string.fault_12v_low,
            R.string.fault_12v_low_description, R.string.fault_12v_low_advice, FaultAction.CLEAR_CODE
        ),
        Definition(
            CHARGE_PORT_LATCH, VehicleSystem.CHARGING, FaultSeverity.INFO, R.string.fault_charge_port,
            R.string.fault_charge_port_description, R.string.fault_charge_port_advice, FaultAction.CLEAR_CODE
        ),
        Definition(
            PACK_HOT_DC, VehicleSystem.BATTERY, FaultSeverity.INFO, R.string.fault_pack_hot,
            R.string.fault_pack_hot_description, R.string.fault_pack_hot_advice, FaultAction.CLEAR_CODE
        )
    )

    private fun tyre(code: String, title: Int) = Definition(
        code, VehicleSystem.TYRES, FaultSeverity.WARNING, title,
        R.string.fault_tyre_low_description, R.string.fault_tyre_low_advice, FaultAction.INFLATE_TYRES
    )

    private val byCode = all.associateBy { it.code }

    fun get(code: String): Definition? = byCode[code]

    fun tyreLowCode(position: TyrePosition): String = when (position) {
        TyrePosition.FRONT_LEFT -> TYRE_LOW_FL
        TyrePosition.FRONT_RIGHT -> TYRE_LOW_FR
        TyrePosition.REAR_LEFT -> TYRE_LOW_RL
        TyrePosition.REAR_RIGHT -> TYRE_LOW_RR
    }
}
