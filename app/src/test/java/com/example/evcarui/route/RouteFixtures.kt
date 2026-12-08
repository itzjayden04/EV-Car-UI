package com.example.evcarui.route

import com.example.evcarui.charging.ChargerStatus
import com.example.evcarui.charging.DemoStations
import com.example.evcarui.data.StationWithChargers

/** Real OSRM / Nominatim responses captured from the live services, and demo stations. */
object RouteFixtures {
    fun text(name: String): String =
        RouteFixtures::class.java.getResource("/route/$name")!!.readText()

    fun osrm(name: String): RouteGeometry = OnlineServices.parseOsrmRoute(text("osrm_$name.json"))

    /** Open-Meteo elevations recorded for the KL → Penang route samples (plain parsing, no Android). */
    fun elevations(): List<Double> =
        Regex("\\[(.*)]").find(text("elevation_kl_penang.json"))!!.groupValues[1].split(",").map { it.trim().toDouble() }

    /** All demo stations with every charger free. */
    fun stations(): List<StationWithChargers> {
        val chargers = DemoStations.chargers().groupBy { it.stationId }
        return DemoStations.stations(0L).map { StationWithChargers(it, chargers.getValue(it.id)) }
    }

    fun withStatus(stations: List<StationWithChargers>, status: ChargerStatus, predicate: (StationWithChargers) -> Boolean) =
        stations.map { s -> if (predicate(s)) s.copy(chargers = s.chargers.map { it.copy(status = status) }) else s }
}
