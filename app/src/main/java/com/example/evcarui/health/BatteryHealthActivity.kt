package com.example.evcarui.health

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.evcarui.R
import com.example.evcarui.applySystemBarInsetsAsPadding
import com.example.evcarui.data.BatteryHealthRecordEntity
import com.example.evcarui.settings.SettingsRepository
import com.example.evcarui.settings.UnitFormatter
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Battery health: state of health and what it means for capacity and range,
 * the degradation history and projection, the warranty outlook, battery
 * management system readings and LFP care tips.
 */
class BatteryHealthActivity : AppCompatActivity() {

    private lateinit var settings: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_battery_health)
        findViewById<View>(R.id.batteryHealthMain).applySystemBarInsetsAsPadding()
        settings = SettingsRepository(this)
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnBatteryCheck).setOnClickListener { runCheck() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                VehicleHealthRepository.ensureSeeded(this@BatteryHealthActivity)
                VehicleHealthRepository.observeHealthRecords(this@BatteryHealthActivity).collect { show(it) }
            }
        }
    }

    private suspend fun show(records: List<BatteryHealthRecordEntity>) {
        val s = VehicleHealthRepository.snapshot(this)
        val vehicle = VehicleHealthRepository.vehicle
        val distance = settings.distanceUnit
        findViewById<TextView>(R.id.tvBatterySubtitle).text = getString(
            R.string.battery_health_subtitle, vehicle.displayName, s.battery.chemistry,
            String.format(Locale.US, "%.1f", vehicle.batteryKwh)
        )
        findViewById<TextView>(R.id.tvBatterySoh).text = HealthFormat.soh(this, s.stateOfHealth)
        findViewById<TextView>(R.id.tvBatteryGrade).setText(HealthFormat.grade(s.grade))
        findViewById<TextView>(R.id.tvBatteryAge).text = getString(
            R.string.battery_age_odometer, String.format(Locale.US, "%.1f", s.ageDays / DAYS_PER_YEAR),
            UnitFormatter.formatDistance(s.odometerKm, distance)
        )
        findViewById<TextView>(R.id.tvStatCapacity).text = String.format(Locale.US, "%.1f kWh", s.usableCapacityKwh)
        findViewById<TextView>(R.id.tvStatRange).text = UnitFormatter.formatDistance(s.fullRangeKm, distance)
        findViewById<TextView>(R.id.tvStatCycles).text = String.format(Locale.US, "%.0f", s.equivalentCycles)
        findViewById<TextView>(R.id.tvStatFastShare).text = String.format(Locale.US, "%.0f%%", s.fastChargeShare * 100)

        // Chart: measurements, then the model's projection from now to the end of the warranty
        val purchased = System.currentTimeMillis() - (s.ageDays * DAY).toLong()
        val measured = records.map { DegradationChartView.Point((it.recordedAt - purchased) / DAY / DAYS_PER_YEAR, it.stateOfHealth) }
        val nowYears = s.ageDays / DAYS_PER_YEAR
        val kmPerYear = s.odometerKm / maxOf(nowYears, 0.1)
        val offset = s.stateOfHealth - BatteryHealthModel.stateOfHealth(s.ageDays, s.odometerKm, s.fastChargeShare)
        val projected = (0..PROJECTION_STEPS).map { i ->
            val years = nowYears + (s.projection.years - nowYears) * i / PROJECTION_STEPS
            DegradationChartView.Point(
                years,
                BatteryHealthModel.stateOfHealth(years * DAYS_PER_YEAR, kmPerYear * years, s.fastChargeShare) + offset * (1 - i.toDouble() / PROJECTION_STEPS)
            )
        }
        findViewById<DegradationChartView>(R.id.chartDegradation).apply {
            setData(measured, projected)
            contentDescription = getString(
                R.string.battery_chart_description, HealthFormat.soh(context, s.stateOfHealth),
                HealthFormat.soh(context, s.projection.stateOfHealth)
            )
        }
        findViewById<TextView>(R.id.tvLossPerYear).text = getString(R.string.battery_loss_per_year, HealthFormat.percent(s.lossPerYear))

        findViewById<TextView>(R.id.tvWarrantyProjection).text = getString(
            R.string.battery_warranty_projection,
            String.format(Locale.US, "%.1f", maxOf(0.0, s.projection.years - nowYears)),
            UnitFormatter.formatDistance(s.projection.odometerKm, distance),
            HealthFormat.soh(this, s.projection.stateOfHealth)
        )
        findViewById<TextView>(R.id.tvWarrantyVerdict).apply {
            setText(if (s.projection.withinWarranty) R.string.battery_warranty_ok else R.string.battery_warranty_claim)
            setTextColor(ContextCompat.getColor(context,
                if (s.projection.withinWarranty) R.color.ev_status_available else R.color.ev_status_busy))
        }
        showReadings(s)
    }

    private fun showReadings(s: HealthSnapshot) {
        val b = s.battery
        val temperature = settings.temperatureUnit
        val rows = listOf(
            R.string.battery_chemistry to getString(R.string.battery_chemistry_value, b.chemistry, b.cellsInSeries),
            R.string.battery_pack_voltage to String.format(Locale.US, "%.1f V", b.packVoltage),
            R.string.battery_cell_range to String.format(Locale.US, "%.3f – %.3f V", b.cellMinVolts, b.cellMaxVolts),
            R.string.battery_cell_spread to String.format(Locale.US, "%.0f mV", b.cellSpreadMillivolts),
            R.string.battery_pack_temperature to UnitFormatter.formatTemperature(b.packTemperatureC, temperature),
            R.string.battery_cell_temperature_spread to String.format(Locale.US, "%.1f °C", b.cellTemperatureSpreadC),
            R.string.battery_insulation to String.format(Locale.US, "%.1f MΩ", b.insulationMegaohms),
            R.string.battery_12v to String.format(Locale.US, "%.1f V", b.twelveVoltVolts),
            R.string.battery_last_full_charge to (s.lastFullChargeAt?.let { HealthFormat.relative(it) } ?: getString(R.string.battery_never))
        )
        val container = findViewById<LinearLayout>(R.id.containerReadings)
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        rows.forEach { (label, value) ->
            val row = inflater.inflate(R.layout.item_reading_row, container, false)
            row.findViewById<TextView>(R.id.tvReadingLabel).setText(label)
            row.findViewById<TextView>(R.id.tvReadingValue).text = value
            container.addView(row)
        }
    }

    private fun runCheck() {
        val button = findViewById<MaterialButton>(R.id.btnBatteryCheck)
        if (!button.isEnabled) return
        button.isEnabled = false
        button.setText(R.string.battery_check_running)
        lifecycleScope.launch {
            try {
                delay(CHECK_MILLIS)
                val record = VehicleHealthRepository.recordBatteryCheck(this@BatteryHealthActivity)
                Snackbar.make(
                    findViewById(R.id.batteryHealthMain),
                    getString(R.string.battery_check_done, HealthFormat.soh(this@BatteryHealthActivity, record.stateOfHealth)),
                    Snackbar.LENGTH_LONG
                ).show()
            } finally {
                button.isEnabled = true
                button.setText(R.string.battery_run_check)
            }
        }
    }

    companion object {
        private const val DAY = 24 * 60 * 60 * 1000.0
        private const val DAYS_PER_YEAR = 365.25
        private const val PROJECTION_STEPS = 24
        private const val CHECK_MILLIS = 1500L
    }
}
