package com.example.evcarui.route

/**
 * Built-in destinations (coordinates from OpenStreetMap). Shown as quick picks,
 * filtered while typing, and used when place search is offline.
 */
object PopularPlaces {

    val all: List<Place> = listOf(
        Place("KL Sentral", "Kuala Lumpur", 3.1343, 101.6866),
        Place("KLCC", "Kuala Lumpur", 3.1593, 101.7133),
        Place("Putrajaya", "Federal Territory", 2.9384, 101.6922),
        Place("Shah Alam", "Selangor", 3.0739, 101.5185),
        Place("Kuala Selangor", "Selangor", 3.3621, 101.3455),
        Place("Genting Highlands", "Pahang", 3.4237, 101.7934),
        Place("Seremban", "Negeri Sembilan", 2.7231, 101.9400),
        Place("Port Dickson", "Negeri Sembilan", 2.5262, 101.8106),
        Place("Melaka", "Bandar Hilir, Melaka", 2.1927, 102.2497),
        Place("Muar", "Johor", 2.0500, 102.5666),
        Place("Batu Pahat", "Johor", 1.9333, 103.0000),
        Place("Johor Bahru", "Johor", 1.4582, 103.7649),
        Place("Bentong", "Pahang", 3.3625, 102.0172),
        Place("Kuantan", "Pahang", 3.7974, 103.3219),
        Place("Cherating", "Pahang", 4.1265, 103.3924),
        Place("Kuala Terengganu", "Terengganu", 5.3296, 103.1383),
        Place("Kota Bharu", "Kelantan", 6.1248, 102.2378),
        Place("Teluk Intan", "Perak", 4.0232, 101.0261),
        Place("Cameron Highlands", "Tanah Rata, Pahang", 4.4707, 101.3776),
        Place("Ipoh", "Perak", 4.5987, 101.0900),
        Place("Taiping", "Perak", 4.8547, 100.7438),
        Place("George Town", "Penang", 5.4142, 100.3287),
        Place("Alor Setar", "Kedah", 6.1232, 100.3683)
    )

    fun filter(query: String): List<Place> {
        val q = query.trim()
        if (q.isEmpty()) return all
        return all.filter { it.name.contains(q, ignoreCase = true) || it.detail.contains(q, ignoreCase = true) }
    }
}
