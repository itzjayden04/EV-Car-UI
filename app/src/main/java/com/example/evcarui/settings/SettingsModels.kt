package com.example.evcarui.settings

/** Distance unit used for range and distances shown in the app. */
enum class DistanceUnit { KM, MILES }

/** Temperature unit used for temperatures shown in the app. */
enum class TemperatureUnit { CELSIUS, FAHRENHEIT }

/** Tyre pressure unit. Malaysian door placards usually give both bar/kPa and psi. */
enum class PressureUnit { BAR, PSI, KPA }

/** Charging connector standards. Used later to filter charging stations. */
enum class ChargingConnector(val displayName: String) {
    CCS("CCS"),
    TYPE_2("Type 2"),
    CHADEMO("CHAdeMO"),
    NACS("NACS")
}
