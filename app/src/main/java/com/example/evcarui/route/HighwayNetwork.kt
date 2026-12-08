package com.example.evcarui.route

import com.example.evcarui.charging.GeoMath
import com.example.evcarui.charging.LatLng
import java.util.PriorityQueue

/**
 * Offline fallback when the routing service cannot be reached: a small graph of
 * Peninsular Malaysia's main expressways through their rest areas.
 *
 * Each edge's road distance is the straight-line distance times a corridor factor,
 * calibrated against real OpenStreetMap routes from KL (North–South north 1.15,
 * south 1.08, East Coast 1.19). Results are labelled as estimates in the app.
 */
object HighwayNetwork {

    private class Node(val name: String, val position: LatLng)
    private class Edge(val to: Int, val km: Double, val minutes: Double)

    /** Average speeds: expressway, and roads joining the expressway. */
    private const val HIGHWAY_KMH = 85.0
    private const val LOCAL_KMH = 45.0
    private const val LOCAL_ROAD_FACTOR = 1.3

    /** Trips shorter than this go direct rather than via the expressways. */
    private const val DIRECT_MAX_KM = 40.0

    private val nodes = listOf(
        Node("Kuala Lumpur", LatLng(3.1343, 101.6866)),        // 0
        Node("R&R Rawang", LatLng(3.32999, 101.5582)),         // 1
        Node("R&R Ulu Bernam", LatLng(3.66312, 101.5200)),     // 2
        Node("R&R Tapah", LatLng(4.17891, 101.2893)),          // 3
        Node("Ipoh", LatLng(4.5975, 101.0901)),                // 4
        Node("R&R Sungai Perak", LatLng(4.71446, 100.9455)),   // 5
        Node("Bukit Gantang", LatLng(4.77291, 100.7624)),      // 6
        Node("R&R Gunung Semanggol", LatLng(4.98890, 100.6652)), // 7
        Node("R&R Sungai Juru", LatLng(5.35262, 100.4212)),    // 8
        Node("George Town", LatLng(5.4141, 100.3288)),         // 9
        Node("R&R Gurun", LatLng(5.83334, 100.4868)),          // 10
        Node("Alor Setar", LatLng(6.1232, 100.3683)),          // 11
        Node("R&R Seremban", LatLng(2.75674, 101.8460)),       // 12
        Node("R&R Ayer Keroh", LatLng(2.39668, 102.2205)),     // 13
        Node("Melaka", LatLng(2.1927, 102.2497)),              // 14
        Node("R&R Pagoh", LatLng(2.12180, 102.7934)),          // 15
        Node("R&R Machap", LatLng(1.89596, 103.2282)),         // 16
        Node("Johor Bahru", LatLng(1.4600, 103.7620)),         // 17
        Node("R&R Genting Sempah", LatLng(3.35164, 101.7912)), // 18
        Node("Lanchang", LatLng(3.49505, 102.1016)),           // 19
        Node("R&R Temerloh", LatLng(3.51204, 102.4402)),       // 20
        Node("Gambang", LatLng(3.72332, 102.9211)),            // 21
        Node("Kuantan", LatLng(3.7974, 103.3219)),             // 22
        Node("R&R Kijal", LatLng(4.33240, 103.3021)),          // 23
        Node("R&R Paka", LatLng(4.64412, 103.3436)),           // 24
        Node("Kuala Terengganu", LatLng(5.3296, 103.1383)),    // 25
        Node("Kota Bharu", LatLng(6.1248, 102.2378)),          // 26
        Node("R&R Dengkil", LatLng(2.90794, 101.6105)),        // 27
        Node("Tanah Rata", LatLng(4.47069, 101.3776))          // 28
    )

    private const val NORTH = 1.15
    private const val SOUTH = 1.08
    private const val EAST = 1.19

    private val roads: List<Triple<Int, Int, Double>> = listOf(
        // North–South Expressway, northern route
        Triple(0, 1, NORTH), Triple(1, 2, NORTH), Triple(2, 3, NORTH), Triple(3, 4, NORTH),
        Triple(4, 5, NORTH), Triple(5, 6, NORTH), Triple(6, 7, NORTH), Triple(7, 8, NORTH),
        Triple(8, 9, NORTH), Triple(8, 10, NORTH), Triple(10, 11, NORTH),
        // Southern route
        Triple(0, 12, SOUTH), Triple(0, 27, SOUTH), Triple(27, 12, SOUTH), Triple(12, 13, SOUTH),
        Triple(13, 14, 1.3), Triple(13, 15, SOUTH), Triple(15, 16, SOUTH), Triple(16, 17, SOUTH),
        // East Coast Expressway
        Triple(0, 18, EAST), Triple(18, 19, EAST), Triple(19, 20, EAST), Triple(20, 21, EAST),
        Triple(21, 22, EAST), Triple(21, 23, EAST), Triple(23, 24, EAST), Triple(24, 25, EAST),
        Triple(25, 26, 1.3),
        // Cameron Highlands: a winding mountain road from Tapah
        Triple(3, 28, 1.8)
    )

    private val adjacency: List<List<Edge>> = run {
        val lists = List(nodes.size) { mutableListOf<Edge>() }
        for ((a, b, factor) in roads) {
            val km = GeoMath.distanceKm(nodes[a].position, nodes[b].position) * factor
            val minutes = km / HIGHWAY_KMH * 60.0
            lists[a].add(Edge(b, km, minutes))
            lists[b].add(Edge(a, km, minutes))
        }
        lists
    }

    /** Estimated road route from [from] to [to]. */
    fun route(from: LatLng, to: LatLng): RouteGeometry {
        val direct = GeoMath.distanceKm(from, to)
        if (direct <= DIRECT_MAX_KM) return localLeg(listOf(from, to), direct)

        // Join the network at the two nearest nodes at each end
        val starts = nearest(from, 2)
        val ends = nearest(to, 2).associateWith { GeoMath.distanceKm(nodes[it].position, to) * LOCAL_ROAD_FACTOR }

        var best: Pair<Double, List<Int>>? = null
        var bestKm = 0.0
        var bestMinutes = 0.0
        for (start in starts) {
            val joinKm = GeoMath.distanceKm(from, nodes[start].position) * LOCAL_ROAD_FACTOR
            val (km, minutes, previous) = dijkstra(start)
            for ((end, leaveKm) in ends) {
                if (km[end] == Double.MAX_VALUE) continue
                val totalKm = joinKm + km[end] + leaveKm
                val totalMinutes = (joinKm + leaveKm) / LOCAL_KMH * 60.0 + minutes[end]
                if (best == null || totalMinutes < best.first) {
                    best = totalMinutes to path(previous, start, end)
                    bestKm = totalKm
                    bestMinutes = totalMinutes
                }
            }
        }
        val path = best?.second ?: return localLeg(listOf(from, to), direct)
        val points = listOf(from) + path.map { nodes[it].position } + listOf(to)
        return RouteGeometry(points, bestKm, bestMinutes, RouteSource.OFFLINE_ESTIMATE)
    }

    private fun localLeg(points: List<LatLng>, straightKm: Double): RouteGeometry {
        val km = straightKm * LOCAL_ROAD_FACTOR
        return RouteGeometry(points, km, km / LOCAL_KMH * 60.0, RouteSource.OFFLINE_ESTIMATE)
    }

    private fun nearest(point: LatLng, count: Int): List<Int> =
        nodes.indices.sortedBy { GeoMath.distanceKm(point, nodes[it].position) }.take(count)

    /** Shortest driving time from [source] to every node. */
    private fun dijkstra(source: Int): Triple<DoubleArray, DoubleArray, IntArray> {
        val minutes = DoubleArray(nodes.size) { Double.MAX_VALUE }
        val km = DoubleArray(nodes.size) { Double.MAX_VALUE }
        val previous = IntArray(nodes.size) { -1 }
        minutes[source] = 0.0
        km[source] = 0.0
        val queue = PriorityQueue<Pair<Double, Int>>(compareBy { it.first })
        queue.add(0.0 to source)
        while (queue.isNotEmpty()) {
            val (time, node) = queue.poll()!!
            if (time > minutes[node]) continue
            for (edge in adjacency[node]) {
                val candidate = time + edge.minutes
                if (candidate < minutes[edge.to]) {
                    minutes[edge.to] = candidate
                    km[edge.to] = km[node] + edge.km
                    previous[edge.to] = node
                    queue.add(candidate to edge.to)
                }
            }
        }
        return Triple(km, minutes, previous)
    }

    private fun path(previous: IntArray, start: Int, end: Int): List<Int> {
        val path = ArrayList<Int>()
        var node = end
        while (node != -1) {
            path.add(node)
            if (node == start) break
            node = previous[node]
        }
        return path.reversed()
    }
}
