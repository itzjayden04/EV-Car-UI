package com.example.evcarui.route

import com.example.evcarui.charging.LatLng

/**
 * Google's encoded-polyline format (precision 5), as returned by OSRM.
 * https://developers.google.com/maps/documentation/utilities/polylinealgorithm
 */
object Polyline {

    fun decode(encoded: String): List<LatLng> {
        val points = ArrayList<LatLng>()
        var index = 0
        var lat = 0
        var lng = 0
        while (index < encoded.length) {
            val dLat = nextValue(encoded, index).also { index = it.second }.first
            val dLng = nextValue(encoded, index).also { index = it.second }.first
            lat += dLat
            lng += dLng
            points.add(LatLng(lat / 1e5, lng / 1e5))
        }
        return points
    }

    fun encode(points: List<LatLng>): String {
        val out = StringBuilder()
        var lastLat = 0
        var lastLng = 0
        for (p in points) {
            val lat = Math.round(p.latitude * 1e5).toInt()
            val lng = Math.round(p.longitude * 1e5).toInt()
            writeValue(out, lat - lastLat)
            writeValue(out, lng - lastLng)
            lastLat = lat
            lastLng = lng
        }
        return out.toString()
    }

    /** Returns the decoded value and the index after it. */
    private fun nextValue(encoded: String, start: Int): Pair<Int, Int> {
        var index = start
        var shift = 0
        var result = 0
        while (true) {
            val b = encoded[index++].code - 63
            result = result or ((b and 0x1f) shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val value = if (result and 1 != 0) (result shr 1).inv() else result shr 1
        return value to index
    }

    private fun writeValue(out: StringBuilder, value: Int) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            out.append(((0x20 or (v and 0x1f)) + 63).toChar())
            v = v shr 5
        }
        out.append((v + 63).toChar())
    }
}
