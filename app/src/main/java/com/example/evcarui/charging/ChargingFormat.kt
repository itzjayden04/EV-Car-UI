package com.example.evcarui.charging

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.example.evcarui.R
import com.example.evcarui.settings.DistanceUnit
import com.example.evcarui.settings.UnitFormatter
import java.util.Date
import java.util.Locale

/** Turns charging data into display text, shared by the list, map and details screens. */
object ChargingFormat {

    /** "150" for 150.0, "7.4" for 7.4 */
    fun power(kw: Double): String =
        if (kw % 1.0 == 0.0) kw.toInt().toString() else String.format(Locale.US, "%.1f", kw)

    /** Malaysian ringgit, always two decimals: "0.90" */
    fun price(rm: Double): String = String.format(Locale.US, "%.2f", rm)

    fun distance(km: Double, unit: DistanceUnit): String = UnitFormatter.formatShortDistance(km, unit)

    fun waitTime(context: Context, minutes: Int?): String = when {
        minutes == null -> context.getString(R.string.station_all_out_of_service)
        minutes == 0 -> context.getString(R.string.station_wait_none)
        minutes < 60 -> context.getString(R.string.station_wait_minutes, minutes)
        else -> context.getString(R.string.station_wait_hours, minutes / 60, minutes % 60)
    }

    fun availability(context: Context, summary: StationSummary): String =
        if (summary.availability == StationAvailability.UNAVAILABLE)
            context.getString(R.string.station_all_out_of_service)
        else context.getString(R.string.station_available_count, summary.availableCount, summary.totalCount)

    fun openingHours(context: Context, opensAt: Int?, closesAt: Int?): String =
        if (opensAt == null || closesAt == null) context.getString(R.string.station_open_24h)
        else context.getString(R.string.station_hours, clock(context, opensAt), clock(context, closesAt))

    /** Minutes after midnight in the device's 12/24-hour style. */
    fun clock(context: Context, minuteOfDay: Int): String {
        val calendar = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            set(java.util.Calendar.MINUTE, minuteOfDay % 60)
        }
        return DateFormat.getTimeFormat(context).format(calendar.time)
    }

    fun time(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))

    fun connectors(summary: StationSummary): String =
        summary.connectors.joinToString(" · ") { it.displayName }

    @ColorRes
    fun colorFor(availability: StationAvailability): Int = when (availability) {
        StationAvailability.AVAILABLE -> R.color.ev_status_available
        StationAvailability.BUSY -> R.color.ev_status_busy
        StationAvailability.UNAVAILABLE -> R.color.ev_status_unavailable
    }

    @ColorRes
    fun colorFor(status: ChargerStatus): Int = when (status) {
        ChargerStatus.AVAILABLE -> R.color.ev_status_available
        ChargerStatus.OCCUPIED -> R.color.ev_status_busy
        ChargerStatus.OUT_OF_SERVICE -> R.color.ev_status_unavailable
    }

    @DrawableRes
    fun markerFor(availability: StationAvailability): Int = when (availability) {
        StationAvailability.AVAILABLE -> R.drawable.ic_map_pin_available
        StationAvailability.BUSY -> R.drawable.ic_map_pin_busy
        StationAvailability.UNAVAILABLE -> R.drawable.ic_map_pin_unavailable
    }

    /** Current minute of the day (0..1439) in the device's time zone. */
    fun minuteOfDay(now: Long): Int {
        val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
        return calendar.get(java.util.Calendar.HOUR_OF_DAY) * 60 + calendar.get(java.util.Calendar.MINUTE)
    }
}
