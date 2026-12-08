package com.example.evcarui.health

import android.content.Intent
import android.content.res.ColorStateList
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
import com.example.evcarui.data.VehicleDiagnosticEntity
import com.example.evcarui.settings.SettingsRepository
import com.example.evcarui.settings.UnitFormatter
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Vehicle health dashboard: overall status with a full scan, battery state of health,
 * tyre pressures, and the status of each system. Opens Battery Health and Diagnostics.
 */
class VehicleHealthActivity : AppCompatActivity() {

    private lateinit var settings: SettingsRepository
    private var active: List<VehicleDiagnosticEntity> = emptyList()
    private var scanning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_vehicle_health)
        findViewById<View>(R.id.healthMain).applySystemBarInsetsAsPadding()
        settings = SettingsRepository(this)
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.tvHealthSubtitle).text =
            getString(R.string.health_subtitle, VehicleHealthRepository.vehicle.displayName)
        findViewById<View>(R.id.cardBatteryHealth).setOnClickListener {
            startActivity(Intent(this, BatteryHealthActivity::class.java))
        }
        findViewById<View>(R.id.btnViewCodes).setOnClickListener {
            startActivity(Intent(this, DiagnosticsActivity::class.java))
        }
        findViewById<View>(R.id.btnRunScan).setOnClickListener { runScan() }
        findViewById<View>(R.id.btnInflate).setOnClickListener { inflate() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                VehicleHealthRepository.ensureSeeded(this@VehicleHealthActivity)
                VehicleHealthRepository.observeActive(this@VehicleHealthActivity).collect {
                    active = it
                    showFaults()
                    refreshReadings()
                }
            }
        }
    }

    private suspend fun refreshReadings() {
        val snapshot = VehicleHealthRepository.snapshot(this)
        findViewById<TextView>(R.id.tvSoh).text = HealthFormat.soh(this, snapshot.stateOfHealth)
        findViewById<TextView>(R.id.tvGrade).setText(HealthFormat.grade(snapshot.grade))
        findViewById<TextView>(R.id.tvBatterySummary).text = getString(
            R.string.health_battery_summary,
            String.format(java.util.Locale.US, "%.1f kWh", snapshot.usableCapacityKwh),
            UnitFormatter.formatDistance(snapshot.fullRangeKm, settings.distanceUnit)
        )
        findViewById<TextView>(R.id.tvLastScan).text =
            if (snapshot.lastScanAt > 0) getString(R.string.health_last_scan, HealthFormat.relative(snapshot.lastScanAt))
            else getString(R.string.health_never_scanned)
        showTyres(snapshot.tyres)
    }

    private fun showTyres(tyres: List<TyreReading>) {
        val unit = settings.pressureUnit
        findViewById<TyreDiagramView>(R.id.tyreDiagram).setTyres(tyres, unit, settings.temperatureUnit)
        val recommended = UnitFormatter.formatPressure(HealthRules.RECOMMENDED_BAR, unit)
        val issues = tyres.filter { HealthRules.tyreStatus(it.pressureBar) != TyreStatus.OK }
        val status = findViewById<TextView>(R.id.tvTyreStatus)
        status.text = if (issues.isEmpty()) getString(R.string.health_tyres_ok, recommended)
        else issues.joinToString("\n") {
            getString(R.string.health_tyres_issue, getString(HealthFormat.tyreName(it.position)),
                UnitFormatter.formatPressure(it.pressureBar, unit), recommended)
        }
        val worst = issues.map { HealthRules.tyreStatus(it.pressureBar) }.maxByOrNull { it.ordinal }
        status.setTextColor(ContextCompat.getColor(this, worst?.let { HealthFormat.tyreColor(it) } ?: R.color.ev_text_primary))
        findViewById<MaterialButton>(R.id.btnInflate).apply {
            visibility = if (issues.isEmpty()) View.GONE else View.VISIBLE
            text = getString(R.string.health_inflate, recommended)
        }
    }

    private fun showFaults() {
        val severities = active.mapNotNull { FaultCatalog.get(it.code)?.severity }
        val issues = severities.count { it != FaultSeverity.INFO }
        val notices = severities.size - issues
        val overall = HealthRules.overall(severities)
        findViewById<TextView>(R.id.tvOverall).text = when (overall) {
            OverallHealth.GOOD -> if (notices > 0) resources.getQuantityString(R.plurals.health_overall_good_notices, notices, notices)
            else getString(R.string.health_overall_good)
            OverallHealth.ATTENTION -> resources.getQuantityString(R.plurals.health_overall_attention, issues, issues)
            OverallHealth.SERVICE -> resources.getQuantityString(R.plurals.health_overall_service, issues, issues)
        }
        val dotColor = when (overall) {
            OverallHealth.GOOD -> R.color.ev_status_available
            OverallHealth.ATTENTION -> R.color.ev_status_busy
            OverallHealth.SERVICE -> R.color.ev_status_unavailable
        }
        findViewById<View>(R.id.viewOverallDot).backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, dotColor))

        val container = findViewById<LinearLayout>(R.id.containerSystems)
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        VehicleSystem.entries.forEachIndexed { index, system ->
            if (index > 0) inflater.inflate(R.layout.item_divider, container, true)
            val worst = active.mapNotNull { FaultCatalog.get(it.code) }.filter { it.system == system }
                .maxByOrNull { it.severity.ordinal }?.severity
            val row = inflater.inflate(R.layout.item_health_system, container, false)
            row.findViewById<TextView>(R.id.tvSystemIcon).text = system.icon
            row.findViewById<TextView>(R.id.tvSystemName).setText(HealthFormat.system(system))
            val color = ContextCompat.getColor(this, HealthFormat.severityColor(worst))
            row.findViewById<View>(R.id.viewSystemDot).backgroundTintList = ColorStateList.valueOf(color)
            row.findViewById<TextView>(R.id.tvSystemStatus).apply {
                setText(HealthFormat.systemStatus(worst))
                setTextColor(color)
            }
            row.setOnClickListener { startActivity(Intent(this, DiagnosticsActivity::class.java)) }
            container.addView(row)
        }
    }

    /** A full scan takes a few seconds, reading each system in turn, then runs the rules. */
    private fun runScan() {
        if (scanning) return
        scanning = true
        val button = findViewById<MaterialButton>(R.id.btnRunScan)
        val progress = findViewById<LinearProgressIndicator>(R.id.progressScan)
        val step = findViewById<TextView>(R.id.tvScanStep)
        button.isEnabled = false
        button.setText(R.string.health_scanning)
        progress.visibility = View.VISIBLE
        step.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val steps = listOf(
                    R.string.health_scan_step_bms, R.string.health_scan_step_tyres, R.string.health_scan_step_drive,
                    R.string.health_scan_step_charging, R.string.health_scan_step_body
                )
                steps.forEachIndexed { i, text ->
                    step.setText(text)
                    progress.setProgressCompat(i * 100 / steps.size, true)
                    delay(SCAN_STEP_MILLIS)
                }
                progress.setProgressCompat(100, true)
                val result = VehicleHealthRepository.runScan(this@VehicleHealthActivity)
                val message = when {
                    result.found.isNotEmpty() -> resources.getQuantityString(R.plurals.health_scan_done_found, result.found.size, result.found.size)
                    result.cleared.isNotEmpty() -> resources.getQuantityString(R.plurals.health_scan_done_cleared, result.cleared.size, result.cleared.size)
                    else -> getString(R.string.health_scan_done_none)
                }
                refreshReadings()
                Snackbar.make(findViewById(R.id.healthMain), message, Snackbar.LENGTH_LONG).apply {
                    if (result.found.isNotEmpty()) setAction(R.string.health_view_codes) {
                        startActivity(Intent(this@VehicleHealthActivity, DiagnosticsActivity::class.java))
                    }
                }.show()
            } finally {
                scanning = false
                button.isEnabled = true
                button.setText(R.string.health_run_scan)
                progress.visibility = View.GONE
                step.visibility = View.GONE
            }
        }
    }

    private fun inflate() {
        lifecycleScope.launch {
            VehicleHealthRepository.inflateTyres(this@VehicleHealthActivity)
            refreshReadings()
            Snackbar.make(
                findViewById(R.id.healthMain),
                getString(R.string.health_inflated, UnitFormatter.formatPressure(HealthRules.RECOMMENDED_BAR, settings.pressureUnit)),
                Snackbar.LENGTH_SHORT
            ).show()
        }
    }

    companion object {
        private const val SCAN_STEP_MILLIS = 600L
    }
}
