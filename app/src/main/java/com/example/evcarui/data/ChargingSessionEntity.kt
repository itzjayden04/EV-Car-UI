package com.example.evcarui.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.evcarui.charging.SessionStatus
import com.example.evcarui.settings.ChargingConnector

/**
 * One reservation and/or charging session, from booking to payment.
 *
 * Station and charger details are copied in when the session is created, so the
 * history and receipt stay correct even if station data changes later.
 */
@Entity(
    tableName = "charging_sessions",
    indices = [Index(value = ["status"]), Index(value = ["created_at"])]
)
data class ChargingSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val status: SessionStatus,

    // --- Where ---
    @ColumnInfo(name = "station_id") val stationId: Long,
    @ColumnInfo(name = "station_name") val stationName: String,
    @ColumnInfo(name = "charger_id") val chargerId: Long,
    @ColumnInfo(name = "charger_label") val chargerLabel: String,
    val connector: ChargingConnector,
    @ColumnInfo(name = "power_kw") val powerKw: Double,
    @ColumnInfo(name = "price_per_kwh") val pricePerKwh: Double,

    // --- When (epoch millis, real time) ---
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "reserved_at") val reservedAt: Long? = null,
    @ColumnInfo(name = "reservation_expires_at") val reservationExpiresAt: Long? = null,
    @ColumnInfo(name = "started_at") val startedAt: Long? = null,
    @ColumnInfo(name = "ended_at") val endedAt: Long? = null,

    // --- Battery ---
    @ColumnInfo(name = "start_battery_percent") val startBatteryPercent: Double? = null,
    @ColumnInfo(name = "target_battery_percent") val targetBatteryPercent: Int? = null,
    @ColumnInfo(name = "end_battery_percent") val endBatteryPercent: Double? = null,
    @ColumnInfo(name = "energy_kwh") val energyKwh: Double? = null,
    /** Simulated minutes spent charging. */
    @ColumnInfo(name = "charging_minutes") val chargingMinutes: Double? = null,

    // --- Payment (RM) ---
    @ColumnInfo(name = "energy_cost") val energyCost: Double? = null,
    @ColumnInfo(name = "reservation_fee") val reservationFee: Double = 0.0,
    val sst: Double? = null,
    val total: Double? = null,
    @ColumnInfo(name = "payment_method") val paymentMethod: String? = null,
    @ColumnInfo(name = "payment_reference") val paymentReference: String? = null,
    @ColumnInfo(name = "paid_at") val paidAt: Long? = null
) {
    val wasReserved: Boolean get() = reservedAt != null
}
