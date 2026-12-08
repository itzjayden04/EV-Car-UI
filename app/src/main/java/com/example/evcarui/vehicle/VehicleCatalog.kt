package com.example.evcarui.vehicle

import com.example.evcarui.settings.ChargingConnector

/**
 * One electric-car model with the figures route planning needs.
 *
 * Figures are typical published values (usable battery, charging limits) and a
 * realistic mixed-driving consumption, not official test-cycle ranges.
 */
data class VehicleModel(
    val id: String,
    val make: String,
    val model: String,
    /** Usable battery capacity. */
    val batteryKwh: Double,
    /** Typical consumption at highway speeds in mild weather. */
    val whPerKm: Double,
    val maxAcKw: Double,
    val maxDcKw: Double,
    /** Connector used for DC fast charging. AC charging always uses Type 2 in Malaysia. */
    val dcConnector: ChargingConnector
) {
    val displayName: String get() = "$make $model"

    /** Range on a full battery at [whPerKm]. */
    val fullRangeKm: Double get() = batteryKwh * 1000.0 / whPerKm

    /** Battery percentage used per kilometre. */
    val percentPerKm: Double get() = whPerKm / 1000.0 / batteryKwh * 100.0

    /** Connectors this car can charge from. */
    val connectors: Set<ChargingConnector> get() = setOf(ChargingConnector.TYPE_2, dcConnector)
}

/** EV models commonly sold in Malaysia. */
object VehicleCatalog {

    /** The dashboard's car: 60 kWh and 376 km (≈160 Wh/km), as in Phase 3, so 85 % still shows 320 km. */
    val TESLA_MODEL_3 = VehicleModel(
        "tesla_model_3", "Tesla", "Model 3 RWD", 60.0, 60_000.0 / 376.0, 11.0, 170.0, ChargingConnector.CCS
    )

    val all: List<VehicleModel> = listOf(
        TESLA_MODEL_3,
        VehicleModel("tesla_model_y", "Tesla", "Model Y RWD", 60.0, 170.0, 11.0, 170.0, ChargingConnector.CCS),
        VehicleModel("byd_atto_3", "BYD", "Atto 3 Extended", 60.5, 165.0, 7.0, 88.0, ChargingConnector.CCS),
        VehicleModel("byd_dolphin", "BYD", "Dolphin Extended", 60.4, 150.0, 7.0, 88.0, ChargingConnector.CCS),
        VehicleModel("byd_seal", "BYD", "Seal Premium", 82.5, 165.0, 11.0, 150.0, ChargingConnector.CCS),
        VehicleModel("proton_emas_7", "Proton", "e.MAS 7 Premium", 60.2, 165.0, 11.0, 100.0, ChargingConnector.CCS),
        VehicleModel("hyundai_ioniq_5", "Hyundai", "Ioniq 5 Long Range", 77.4, 180.0, 11.0, 230.0, ChargingConnector.CCS),
        VehicleModel("mg_4", "MG", "4 Long Range", 61.7, 165.0, 11.0, 135.0, ChargingConnector.CCS),
        VehicleModel("volvo_ex30", "Volvo", "EX30 Extended", 64.0, 170.0, 11.0, 153.0, ChargingConnector.CCS),
        VehicleModel("bmw_ix1", "BMW", "iX1 eDrive20", 64.7, 175.0, 11.0, 130.0, ChargingConnector.CCS),
        VehicleModel("smart_1", "smart", "#1 Pro+", 62.0, 170.0, 22.0, 150.0, ChargingConnector.CCS),
        VehicleModel("nissan_leaf", "Nissan", "Leaf 40 kWh", 39.0, 160.0, 6.6, 50.0, ChargingConnector.CHADEMO)
    )

    val default: VehicleModel get() = TESLA_MODEL_3

    fun byId(id: String?): VehicleModel = all.firstOrNull { it.id == id } ?: default
}
