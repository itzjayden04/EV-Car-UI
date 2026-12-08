package com.example.evcarui.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.evcarui.health.FaultStatus

/**
 * A fault code found by a diagnostic scan. Only the code is stored; its title,
 * system, severity and advice come from [com.example.evcarui.health.FaultCatalog].
 */
@Entity(tableName = "vehicle_diagnostics", indices = [Index(value = ["status"]), Index(value = ["code"])])
data class VehicleDiagnosticEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val code: String,
    /** Reading or extra detail when found, e.g. "2.55" (bar) for a low tyre. */
    val detail: String,
    val status: FaultStatus,
    @ColumnInfo(name = "detected_at") val detectedAt: Long,
    @ColumnInfo(name = "cleared_at") val clearedAt: Long? = null,
    /** How it was resolved, e.g. "Tyres inflated" or "Cleared by scan". */
    val resolution: String? = null
)
