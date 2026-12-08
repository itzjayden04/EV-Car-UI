package com.example.evcarui.route

import com.example.evcarui.charging.LatLng
import org.junit.Assert.assertEquals
import org.junit.Test

class PolylineTest {

    @Test
    fun decodesGooglesReferenceExample() {
        val points = Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(listOf(LatLng(38.5, -120.2), LatLng(40.7, -120.95), LatLng(43.252, -126.453)), points)
    }

    @Test
    fun encodeThenDecode_returnsTheSamePoints() {
        val points = listOf(LatLng(3.1343, 101.6866), LatLng(5.41416, 100.32874), LatLng(-0.00001, 0.0))
        assertEquals(points, Polyline.decode(Polyline.encode(points)))
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", Polyline.encode(Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")))
    }
}
