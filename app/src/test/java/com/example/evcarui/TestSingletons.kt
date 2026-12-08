package com.example.evcarui

import com.example.evcarui.charging.ChargingRepository
import com.example.evcarui.data.EVCarDatabase

/** Resets app-wide singletons between Robolectric tests (each test gets a fresh app). */
object TestSingletons {
    fun reset() {
        setFlag(ChargingRepository, "seedChecked")
        setFlag(ActivityLogRepository, "legacyMigrationChecked")
        EVCarDatabase::class.java.getDeclaredField("instance").apply {
            isAccessible = true
            (get(null) as EVCarDatabase?)?.close()
            set(null, null)
        }
    }

    private fun setFlag(target: Any, field: String) {
        target::class.java.getDeclaredField(field).apply {
            isAccessible = true
            setBoolean(target, false)
        }
    }
}
