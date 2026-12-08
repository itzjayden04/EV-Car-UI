package com.example.evcarui.health

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import com.example.evcarui.R
import com.example.evcarui.data.VehicleDiagnosticEntity
import com.example.evcarui.settings.SettingsRepository
import com.example.evcarui.settings.UnitFormatter
import java.util.Locale

/** Text and colours shared by the health screens. */
object HealthFormat {

    fun percent(value: Double): String = String.format(Locale.US, "%.1f", value)

    fun soh(context: Context, value: Double): String = context.getString(R.string.health_soh, percent(value))

    @StringRes
    fun grade(grade: BatteryHealthModel.Grade): Int = when (grade) {
        BatteryHealthModel.Grade.EXCELLENT -> R.string.health_grade_excellent
        BatteryHealthModel.Grade.GOOD -> R.string.health_grade_good
        BatteryHealthModel.Grade.FAIR -> R.string.health_grade_fair
        BatteryHealthModel.Grade.WORN -> R.string.health_grade_worn
    }

    @StringRes
    fun tyreName(position: TyrePosition): Int = when (position) {
        TyrePosition.FRONT_LEFT -> R.string.health_tyre_fl
        TyrePosition.FRONT_RIGHT -> R.string.health_tyre_fr
        TyrePosition.REAR_LEFT -> R.string.health_tyre_rl
        TyrePosition.REAR_RIGHT -> R.string.health_tyre_rr
    }

    @StringRes
    fun tyreStatus(status: TyreStatus): Int = when (status) {
        TyreStatus.OK -> R.string.health_tyre_status_ok
        TyreStatus.LOW -> R.string.health_tyre_status_low
        TyreStatus.VERY_LOW -> R.string.health_tyre_status_very_low
        TyreStatus.HIGH -> R.string.health_tyre_status_high
    }

    @ColorRes
    fun tyreColor(status: TyreStatus): Int = when (status) {
        TyreStatus.OK -> R.color.ev_status_available
        TyreStatus.LOW, TyreStatus.HIGH -> R.color.ev_status_busy
        TyreStatus.VERY_LOW -> R.color.ev_status_unavailable
    }

    @StringRes
    fun severity(severity: FaultSeverity): Int = when (severity) {
        FaultSeverity.INFO -> R.string.severity_info
        FaultSeverity.WARNING -> R.string.severity_warning
        FaultSeverity.CRITICAL -> R.string.severity_critical
    }

    @ColorRes
    fun severityColor(severity: FaultSeverity?): Int = when (severity) {
        null -> R.color.ev_status_available
        FaultSeverity.INFO -> R.color.ev_purple
        FaultSeverity.WARNING -> R.color.ev_status_busy
        FaultSeverity.CRITICAL -> R.color.ev_status_unavailable
    }

    @StringRes
    fun system(system: VehicleSystem): Int = when (system) {
        VehicleSystem.BATTERY -> R.string.health_system_battery
        VehicleSystem.DRIVE_MOTOR -> R.string.health_system_drive
        VehicleSystem.CHARGING -> R.string.health_system_charging
        VehicleSystem.TYRES -> R.string.health_system_tyres
        VehicleSystem.BRAKES -> R.string.health_system_brakes
        VehicleSystem.CLIMATE -> R.string.health_system_climate
        VehicleSystem.BODY_12V -> R.string.health_system_body
    }

    @StringRes
    fun systemStatus(worst: FaultSeverity?): Int = when (worst) {
        null -> R.string.health_system_ok
        FaultSeverity.INFO -> R.string.health_system_notice
        FaultSeverity.WARNING -> R.string.health_system_check
        FaultSeverity.CRITICAL -> R.string.health_system_critical
    }

    @StringRes
    fun action(action: FaultAction): Int = when (action) {
        FaultAction.INFLATE_TYRES -> R.string.fault_action_inflate
        FaultAction.MARK_SERVICED -> R.string.fault_action_serviced
        FaultAction.CLEAR_CODE -> R.string.fault_action_clear
        FaultAction.FIND_CHARGER -> R.string.fault_action_find_charger
    }

    /** The stored reading of a fault, in the user's units; empty when there is none. */
    fun detail(context: Context, fault: VehicleDiagnosticEntity): String {
        val settings = SettingsRepository(context)
        val pressure = { bar: Double -> UnitFormatter.formatPressure(bar, settings.pressureUnit) }
        val value = fault.detail.toDoubleOrNull()
        return when {
            fault.code == FaultCatalog.TYRE_VERY_LOW -> TyrePosition.entries.firstOrNull { it.name == fault.detail }
                ?.let { context.getString(R.string.fault_detail_tyre_position, context.getString(tyreName(it))) }.orEmpty()
            FaultCatalog.get(fault.code)?.system == VehicleSystem.TYRES && value != null ->
                context.getString(R.string.fault_detail_tyre, pressure(value), pressure(HealthRules.RECOMMENDED_BAR))
            fault.code == FaultCatalog.CABIN_FILTER_DUE && value != null ->
                context.getString(R.string.fault_detail_filter, fault.detail)
            fault.code == FaultCatalog.LFP_CALIBRATION ->
                if (value != null) context.getString(R.string.fault_detail_full_charge, fault.detail)
                else context.getString(R.string.fault_detail_no_full_charge)
            fault.code == FaultCatalog.TWELVE_VOLT_LOW && value != null -> context.getString(R.string.fault_detail_12v, fault.detail)
            fault.code == FaultCatalog.PACK_HOT_DC && value != null ->
                context.getString(R.string.fault_detail_pack_hot, UnitFormatter.formatTemperature(value, settings.temperatureUnit))
            else -> ""
        }
    }

    fun relative(time: Long, now: Long = System.currentTimeMillis()): String =
        DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString()
}
