package com.example.evcarui.vehicle

import com.example.evcarui.charging.DemoVehicle
import com.example.evcarui.settings.ChargingConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleCatalogTest {

    @Test
    fun dashboardCar_keepsThePhase3Figures() {
        assertEquals(376.0, VehicleCatalog.TESLA_MODEL_3.fullRangeKm, 1e-9)
        assertEquals(320.0, DemoVehicle.FULL_RANGE_KM * 0.85, 0.5)
        assertEquals(60.0, DemoVehicle.BATTERY_CAPACITY_KWH, 0.0)
    }

    @Test
    fun catalog_isConsistent() {
        val all = VehicleCatalog.all
        assertEquals(all.size, all.map { it.id }.toSet().size)
        all.forEach {
            assertTrue(it.displayName, it.fullRangeKm in 200.0..550.0)
            assertTrue(ChargingConnector.TYPE_2 in it.connectors)
        }
        assertEquals(VehicleCatalog.default, VehicleCatalog.byId("unknown"))
    }
}
