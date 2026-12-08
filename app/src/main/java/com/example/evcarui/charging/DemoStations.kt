package com.example.evcarui.charging

import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.data.ChargingStationEntity
import com.example.evcarui.settings.ChargingConnector
import com.example.evcarui.settings.ChargingConnector.CCS
import com.example.evcarui.settings.ChargingConnector.CHADEMO
import com.example.evcarui.settings.ChargingConnector.NACS
import com.example.evcarui.settings.ChargingConnector.TYPE_2

/**
 * Demonstration charging stations: the Klang Valley, highway rest areas (R&R) on the
 * North–South and East Coast expressways, and city centres across Peninsular Malaysia.
 *
 * Locations are real neighbourhoods and rest areas, but operators, chargers,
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
            listOf("Klang Bak Kut Teh House|Restaurant|160", "Kopi O Corner|Café|70")),

        // ---- Added in Phase 4: highway rest areas (real R&R locations) and city centres ----
        // Stations are only ever appended, so existing station ids never change.
        Spec("HighwayVolt R&R Rawang", "HighwayVolt", "Kawasan Rehat Rawang (northbound), North–South Expressway, Selangor",
            3.32999, 101.5582, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Rawang|Food court|60", "Kedai Serbaneka Rawang|Convenience store|40")),
        Spec("HighwayVolt R&R Ulu Bernam", "HighwayVolt", "Kawasan Rehat Ulu Bernam, North–South Expressway, Selangor",
            3.66312, 101.52, null,
            listOf(Plug(CCS, 60.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Ulu Bernam|Food court|60", "Kedai Serbaneka Ulu Bernam|Convenience store|40")),
        Spec("HighwayVolt R&R Tapah", "HighwayVolt", "Kawasan Rehat Tapah, North–South Expressway, Perak",
            4.17891, 101.2893, null,
            listOf(Plug(CCS, 180.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Tapah|Food court|60", "Kedai Serbaneka Tapah|Convenience store|40", "Tapah Highway Inn|Hotel|1800")),
        Spec("HighwayVolt R&R Sungai Perak", "HighwayVolt", "Kawasan Rehat Sungai Perak, North–South Expressway, Kuala Kangsar, Perak",
            4.71446, 100.9455, null,
            listOf(Plug(CCS, 60.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Sungai Perak|Food court|60", "Kedai Serbaneka Sungai Perak|Convenience store|40")),
        Spec("HighwayVolt Bukit Gantang", "HighwayVolt", "Hentian Sebelah Bukit Gantang, North–South Expressway, Perak",
            4.77291, 100.7624, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Bukit Gantang|Food court|60", "Kedai Serbaneka Bukit Gantang|Convenience store|40")),
        Spec("HighwayVolt R&R Gunung Semanggol", "HighwayVolt", "Kawasan Rehat Gunung Semanggol, North–South Expressway, Kerian, Perak",
            4.9889, 100.6652, null,
            listOf(Plug(CCS, 180.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Gunung Semanggol|Food court|60", "Kedai Serbaneka Gunung Semanggol|Convenience store|40")),
        Spec("HighwayVolt R&R Sungai Juru", "HighwayVolt", "Kawasan Rehat Sungai Juru, North–South Expressway, Seberang Perai, Penang",
            5.35262, 100.4212, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Juru|Food court|60", "Kedai Serbaneka Juru|Convenience store|40", "Juru Stay Hotel|Hotel|2200")),
        Spec("HighwayVolt R&R Gurun", "HighwayVolt", "Kawasan Rehat Gurun, North–South Expressway, Kedah",
            5.83334, 100.4868, null,
            listOf(Plug(CCS, 60.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Gurun|Food court|60", "Kedai Serbaneka Gurun|Convenience store|40")),
        Spec("HighwayVolt R&R Dengkil", "HighwayVolt", "Kawasan Rehat Dengkil, ELITE Highway, Selangor",
            2.90794, 101.6105, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Dengkil|Food court|60", "Kedai Serbaneka Dengkil|Convenience store|40")),
        Spec("HighwayVolt R&R Seremban", "HighwayVolt", "Kawasan Rehat Seremban, North–South Expressway, Negeri Sembilan",
            2.75674, 101.846, null,
            listOf(Plug(CCS, 180.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Seremban|Food court|60", "Kedai Serbaneka Seremban|Convenience store|40")),
        Spec("HighwayVolt R&R Ayer Keroh", "HighwayVolt", "Kawasan Rehat Ayer Keroh, North–South Expressway, Melaka",
            2.39668, 102.2205, null,
            listOf(Plug(CCS, 180.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Ayer Keroh|Food court|60", "Kedai Serbaneka Ayer Keroh|Convenience store|40", "Ayer Keroh Garden Hotel|Hotel|2500")),
        Spec("HighwayVolt R&R Pagoh", "HighwayVolt", "Kawasan Rehat Pagoh (southbound), North–South Expressway, Johor",
            2.1218, 102.7934, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Pagoh|Food court|60", "Kedai Serbaneka Pagoh|Convenience store|40")),
        Spec("HighwayVolt R&R Machap", "HighwayVolt", "Kawasan Rehat Machap, North–South Expressway, Kluang, Johor",
            1.89596, 103.2282, null,
            listOf(Plug(CCS, 60.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Machap|Food court|60", "Kedai Serbaneka Machap|Convenience store|40")),
        Spec("HighwayVolt R&R Genting Sempah", "HighwayVolt", "Kawasan Rehat Genting Sempah, Karak Highway, Pahang",
            3.35164, 101.7912, null,
            listOf(Plug(CCS, 180.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Genting Sempah|Food court|60", "Kedai Serbaneka Genting Sempah|Convenience store|40")),
        Spec("HighwayVolt Lanchang", "HighwayVolt", "Hentian Sebelah Lanchang, East Coast Expressway, Pahang",
            3.49505, 102.1016, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Lanchang|Food court|60", "Kedai Serbaneka Lanchang|Convenience store|40")),
        Spec("HighwayVolt R&R Temerloh", "HighwayVolt", "Kawasan Rehat Temerloh, East Coast Expressway, Pahang",
            3.51204, 102.4402, null,
            listOf(Plug(CCS, 60.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Temerloh|Food court|60", "Kedai Serbaneka Temerloh|Convenience store|40", "Temerloh Riverside Lodge|Hotel|3000")),
        Spec("HighwayVolt Gambang", "HighwayVolt", "Hentian Sebelah Gambang, East Coast Expressway, Kuantan, Pahang",
            3.72332, 102.9211, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Gambang|Food court|60", "Kedai Serbaneka Gambang|Convenience store|40")),
        Spec("HighwayVolt R&R Kijal", "HighwayVolt", "Kawasan Rehat Kijal, East Coast Expressway 2, Terengganu",
            4.3324, 103.3021, null,
            listOf(Plug(CCS, 60.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Kijal|Food court|60", "Kedai Serbaneka Kijal|Convenience store|40")),
        Spec("HighwayVolt R&R Paka", "HighwayVolt", "R&R Paka, East Coast Expressway 2, Dungun, Terengganu",
            4.64412, 103.3436, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Surau", "Food court", "Petrol station", "24h security"),
            listOf("Medan Selera Paka|Food court|60", "Kedai Serbaneka Paka|Convenience store|40")),
        Spec("VoltHub Ipoh", "VoltHub", "Jalan Sultan Idris Shah, 30000 Ipoh, Perak",
            4.5975, 101.0901, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Café", "Covered parking", "Wi-Fi"),
            listOf("Kedai Kopi Ipoh Lama|Café|150", "Restoran Nga Choy Kai|Restaurant|300", "Ipoh Heritage Hotel|Hotel|400")),
        Spec("ChargeNest George Town", "ChargeNest", "Jalan Penang, 10000 George Town, Pulau Pinang",
            5.4141, 100.3288, null,
            listOf(Plug(CCS, 60.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Café", "Covered parking", "Wi-Fi"),
            listOf("Hawker Lane Penang|Food court|200", "Kopi Tiam Lebuh|Café|120", "Straits Quay Hotel|Hotel|350")),
        Spec("PlugPoint MY Alor Setar", "PlugPoint MY", "Jalan Sultan Badlishah, 05000 Alor Setar, Kedah",
            6.1232, 100.3683, null,
            listOf(Plug(CCS, 60.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Café", "Covered parking", "Wi-Fi"),
            listOf("Nasi Lemak Kedah|Restaurant|180", "Alor Setar City Hotel|Hotel|500")),
        Spec("VoltHub Melaka", "VoltHub", "Jalan Merdeka, Bandar Hilir, 75000 Melaka",
            2.1927, 102.2497, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Café", "Covered parking", "Wi-Fi"),
            listOf("Chicken Rice Ball House|Restaurant|250", "Jonker Café|Café|400", "Bandar Hilir Suites|Hotel|300")),
        Spec("EcoAmp Johor Bahru", "EcoAmp", "Jalan Wong Ah Fook, 80000 Johor Bahru, Johor",
            1.46, 103.762, null,
            listOf(Plug(CCS, 180.0, 2), Plug(CHADEMO, 50.0), Plug(TYPE_2, 22.0, 2)),
            listOf("Restroom", "Café", "Covered parking", "Wi-Fi"),
            listOf("Restoran Laksa Johor|Restaurant|200", "JB Sentral Hotel|Hotel|450")),
        Spec("ChargeNest Kuantan", "ChargeNest", "Jalan Teluk Sisek, 25000 Kuantan, Pahang",
            3.7974, 103.3219, null,
            listOf(Plug(CCS, 120.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Café", "Covered parking", "Wi-Fi"),
            listOf("Ikan Bakar Teluk Cempedak|Restaurant|600", "Kuantan Bay Hotel|Hotel|500")),
        Spec("PlugPoint MY Kuala Terengganu", "PlugPoint MY", "Jalan Sultan Zainal Abidin, 20000 Kuala Terengganu",
            5.3296, 103.1383, null,
            listOf(Plug(CCS, 60.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Café", "Covered parking", "Wi-Fi"),
            listOf("Keropok Lekor Corner|Café|200", "KT Waterfront Hotel|Hotel|400")),
        Spec("EcoAmp Kota Bharu", "EcoAmp", "Jalan Hamzah, 15050 Kota Bharu, Kelantan",
            6.1248, 102.2378, null,
            listOf(Plug(CCS, 60.0, 2), Plug(TYPE_2, 22.0)),
            listOf("Restroom", "Café", "Covered parking", "Wi-Fi"),
            listOf("Nasi Kerabu Siti|Restaurant|250", "Kota Bharu Inn|Hotel|350"))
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
