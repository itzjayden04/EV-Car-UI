package com.example.evcarui.charging

import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.data.ChargingStationEntity
import com.example.evcarui.settings.ChargingConnector
import com.example.evcarui.settings.ChargingConnector.CCS
import com.example.evcarui.settings.ChargingConnector.CHADEMO
import com.example.evcarui.settings.ChargingConnector.NACS
import com.example.evcarui.settings.ChargingConnector.TYPE_2

/**
 * Demonstration charging stations around the Klang Valley, Malaysia.
 *
 * Locations are real neighbourhoods, but operators, station names, chargers,
 * prices and nearby places are fictional. The app labels all of this as demo data.
 * Real data would come from a charging-network API in a later version.
 */
object DemoStations {

    /** Fallback position when location is unavailable: KL Sentral, Kuala Lumpur. */
    const val DEMO_LATITUDE = 3.1343
    const val DEMO_LONGITUDE = 101.6866

    // Typical Malaysian public-charging prices (RM per kWh), by charger type
    private const val PRICE_AC = 0.90
    private const val PRICE_AC_SLOW = 0.70
    private const val PRICE_DC = 1.20
    private const val PRICE_DC_ULTRA = 1.50

    private val MALL_HOURS = 10 * 60 to 22 * 60
    private val OFFICE_HOURS = 7 * 60 to 23 * 60

    /** One charger in the compact station definitions below. */
    private data class Plug(val connector: ChargingConnector, val powerKw: Double, val count: Int = 1)

    private data class Spec(
        val name: String,
        val operator: String,
        val address: String,
        val latitude: Double,
        val longitude: Double,
        val hours: Pair<Int, Int>?,
        val plugs: List<Plug>,
        val facilities: List<String>,
        val nearby: List<String>
    )

    private val specs = listOf(
        Spec("VoltHub KL Sentral", "VoltHub", "Jalan Stesen Sentral 5, 50470 Kuala Lumpur",
            3.1336, 101.6863, null,
            listOf(Plug(CCS, 120.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Café", "Covered parking", "24h security"),
            listOf("Restoran Nasi Kandar Sentral|Restaurant|90", "Kopi Corner|Café|60", "Sentral Mart|Convenience store|120")),
        Spec("ChargeNest Bangsar South", "ChargeNest", "Jalan Kerinchi, Bangsar South, 59200 Kuala Lumpur",
            3.1108, 101.6658, OFFICE_HOURS,
            listOf(Plug(CCS, 60.0, 2), Plug(TYPE_2, 11.0, 4)),
            listOf("Restroom", "Wi-Fi", "Covered parking", "Surau"),
            listOf("The Sushi Bar|Restaurant|150", "Brew Lab|Café|80")),
        Spec("PlugPoint Mid Valley", "PlugPoint MY", "Lingkaran Syed Putra, Mid Valley City, 59200 Kuala Lumpur",
            3.1177, 101.6773, MALL_HOURS,
            listOf(Plug(CCS, 180.0, 2), Plug(NACS, 250.0, 2), Plug(TYPE_2, 22.0, 4)),
            listOf("Restroom", "Shopping mall", "Food court", "Surau", "Covered parking"),
            listOf("Mid Valley Food Court|Food court|50", "Noodle House|Restaurant|110", "Bubble Tea Co.|Café|70")),
        Spec("EcoAmp Bukit Bintang", "EcoAmp", "Jalan Bukit Bintang, 55100 Kuala Lumpur",
            3.1466, 101.7113, MALL_HOURS,
            listOf(Plug(CCS, 60.0), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Shopping mall", "Covered parking"),
            listOf("Jalan Alor Street Food|Restaurant|300", "Teh Tarik Place|Café|140")),
        Spec("VoltHub KLCC", "VoltHub", "Jalan Ampang, 50088 Kuala Lumpur",
            3.1580, 101.7120, MALL_HOURS,
            listOf(Plug(CCS, 150.0, 2), Plug(TYPE_2, 22.0, 6)),
            listOf("Restroom", "Shopping mall", "Food court", "Surau", "Covered parking"),
            listOf("Suria Food Hall|Food court|80", "Park View Café|Café|200")),
        Spec("ChargeNest Mont Kiara", "ChargeNest", "Jalan Kiara, Mont Kiara, 50480 Kuala Lumpur",
            3.1713, 101.6505, null,
            listOf(Plug(CCS, 60.0), Plug(CHADEMO, 50.0), Plug(TYPE_2, 7.4, 3)),
            listOf("Café", "Convenience store", "24h security"),
            listOf("Kiara Bistro|Restaurant|120", "24/7 Mart Kiara|Convenience store|40")),
        Spec("PlugPoint Damansara Utama", "PlugPoint MY", "Jalan SS21/37, Damansara Utama, 47400 Petaling Jaya",
            3.1360, 101.6231, OFFICE_HOURS,
            listOf(Plug(CCS, 50.0), Plug(TYPE_2, 11.0, 2)),
            listOf("Restroom", "Café"),
            listOf("Uptown Night Market|Food court|250", "Roti Canai Corner|Restaurant|90")),
        Spec("EcoAmp SS2 Petaling Jaya", "EcoAmp", "Jalan SS2/24, 47300 Petaling Jaya",
            3.1182, 101.6219, null,
            listOf(Plug(TYPE_2, 22.0, 2), Plug(TYPE_2, 3.7, 2)),
            listOf("Convenience store", "24h security"),
            listOf("SS2 Hawker Centre|Food court|150", "Kedai Kopi SS2|Café|60")),
        Spec("VoltHub Subang Jaya SS15", "VoltHub", "Jalan SS15/4, 47500 Subang Jaya",
            3.0779, 101.5868, null,
            listOf(Plug(CCS, 120.0), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Café", "24h security"),
            listOf("Student Café SS15|Café|70", "Mamak Bistro|Restaurant|110")),
        Spec("ChargeNest Shah Alam Seksyen 13", "ChargeNest", "Persiaran Kayangan, Seksyen 13, 40100 Shah Alam",
            3.0738, 101.5183, MALL_HOURS,
            listOf(Plug(CCS, 60.0, 2), Plug(TYPE_2, 11.0, 2)),
            listOf("Restroom", "Shopping mall", "Surau", "Covered parking"),
            listOf("Seksyen 13 Food Court|Food court|100", "Nasi Lemak Stall|Restaurant|180")),
        Spec("PlugPoint Puchong", "PlugPoint MY", "Jalan Puteri 1/2, Bandar Puteri, 47100 Puchong",
            3.0232, 101.6168, null,
            listOf(Plug(CCS, 180.0, 2), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Convenience store", "24h security"),
            listOf("Puteri Seafood|Restaurant|200", "Coffee Stop|Café|50")),
        Spec("EcoAmp Cyberjaya", "EcoAmp", "Persiaran Multimedia, 63000 Cyberjaya",
            2.9221, 101.6552, OFFICE_HOURS,
            listOf(Plug(CCS, 60.0), Plug(NACS, 250.0), Plug(TYPE_2, 11.0, 4)),
            listOf("Restroom", "Wi-Fi", "Café", "Covered parking"),
            listOf("Tech Park Canteen|Food court|100", "Cyber Café Latte|Café|60")),
        Spec("VoltHub Putrajaya Presint 1", "VoltHub", "Persiaran Perdana, Presint 1, 62000 Putrajaya",
            2.9264, 101.6964, null,
            listOf(Plug(CCS, 120.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Surau", "24h security"),
            listOf("Presint Food Court|Food court|150", "Lakeside Café|Café|300")),
        Spec("ChargeNest Cheras", "ChargeNest", "Jalan Cerdas, Taman Connaught, 56000 Kuala Lumpur",
            3.0821, 101.7381, null,
            listOf(Plug(CCS, 50.0), Plug(TYPE_2, 7.4, 2)),
            listOf("Convenience store"),
            listOf("Connaught Night Market|Food court|200", "Dim Sum House|Restaurant|120")),
        Spec("PlugPoint Ampang Point", "PlugPoint MY", "Jalan Mamanda 3, 68000 Ampang",
            3.1590, 101.7600, MALL_HOURS,
            listOf(Plug(CCS, 60.0), Plug(TYPE_2, 22.0, 3)),
            listOf("Restroom", "Shopping mall", "Surau"),
            listOf("Ampang Yong Tau Foo|Restaurant|250", "Point Café|Café|40")),
        Spec("EcoAmp Wangsa Maju", "EcoAmp", "Jalan 2/27A, Wangsa Maju, 53300 Kuala Lumpur",
            3.2051, 101.7309, null,
            listOf(Plug(TYPE_2, 22.0, 2), Plug(TYPE_2, 3.7, 1)),
            listOf("Convenience store"),
            listOf("Wangsa Walk Food Court|Food court|180")),
        Spec("VoltHub Kepong", "VoltHub", "Jalan Metro Prima, Kepong, 52100 Kuala Lumpur",
            3.2149, 101.6401, null,
            listOf(Plug(CCS, 150.0, 2), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Café", "24h security"),
            listOf("Kepong Bak Kut Teh|Restaurant|220", "Metro Kopitiam|Café|90")),
        Spec("ChargeNest Klang", "ChargeNest", "Jalan Meru, 41050 Klang",
            3.0449, 101.4451, OFFICE_HOURS,
            listOf(Plug(CCS, 60.0), Plug(CHADEMO, 50.0), Plug(TYPE_2, 11.0, 2)),
            listOf("Restroom", "Surau"),
            listOf("Klang Bak Kut Teh House|Restaurant|160", "Kopi O Corner|Café|70"))
    )

    /** Builds all demo stations. Chargers start AVAILABLE; availability is simulated afterwards. */
    fun stations(now: Long): List<ChargingStationEntity> = specs.mapIndexed { index, spec ->
        ChargingStationEntity(
            id = stationId(index),
            name = spec.name,
            operatorName = spec.operator,
            address = spec.address,
            latitude = spec.latitude,
            longitude = spec.longitude,
            opensAtMinute = spec.hours?.first,
            closesAtMinute = spec.hours?.second,
            facilities = spec.facilities,
            nearbyPlaces = spec.nearby,
            queueLength = 0,
            availabilityUpdatedAt = now
        )
    }

    fun chargers(): List<ChargerEntity> = specs.flatMapIndexed { index, spec ->
        val stationId = stationId(index)
        var bay = 0
        spec.plugs.flatMap { plug ->
            List(plug.count) {
                bay++
                ChargerEntity(
                    id = stationId * 100 + bay,
                    stationId = stationId,
                    label = "Bay $bay",
                    connector = plug.connector,
                    powerKw = plug.powerKw,
                    pricePerKwh = priceFor(plug),
                    status = ChargerStatus.AVAILABLE,
                    occupiedUntilMillis = null
                )
            }
        }
    }

    private fun stationId(index: Int): Long = (index + 1).toLong()

    private fun priceFor(plug: Plug): Double = when {
        plug.connector.isDc && plug.powerKw >= 100 -> PRICE_DC_ULTRA
        plug.connector.isDc -> PRICE_DC
        plug.powerKw <= 3.7 -> PRICE_AC_SLOW
        else -> PRICE_AC
    }
}
