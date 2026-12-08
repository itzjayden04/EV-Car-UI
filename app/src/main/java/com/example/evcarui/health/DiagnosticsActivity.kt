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
import com.example.evcarui.charging.ChargingStationsActivity
import com.example.evcarui.data.VehicleDiagnosticEntity
import com.example.evcarui.settings.SettingsRepository
import com.example.evcarui.settings.UnitFormatter
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Fault codes: active ones with the action that fixes each, and the history of cleared codes. */
class DiagnosticsActivity : AppCompatActivity() {

    private lateinit var tabs: TabLayout
    private var active: List<VehicleDiagnosticEntity> = emptyList()
    private var cleared: List<VehicleDiagnosticEntity> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_diagnostics)
        findViewById<View>(R.id.diagnosticsMain).applySystemBarInsetsAsPadding()
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }

        tabs = findViewById(R.id.tabsDiagnostics)
        tabs.addTab(tabs.newTab())
        tabs.addTab(tabs.newTab())
        savedInstanceState?.getInt(STATE_TAB)?.let { tabs.getTabAt(it)?.select() }
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = render()
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                VehicleHealthRepository.ensureSeeded(this@DiagnosticsActivity)
                VehicleHealthRepository.observeActive(this@DiagnosticsActivity)
                    .combine(VehicleHealthRepository.observeCleared(this@DiagnosticsActivity)) { a, c -> a to c }
                    .collect { (a, c) ->
                        active = a
                        cleared = c
                        render()
                    }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TAB, tabs.selectedTabPosition)
    }

    private fun render() {
        tabs.getTabAt(0)?.text = getString(R.string.diagnostics_tab_active, active.size)
        tabs.getTabAt(1)?.text = getString(R.string.diagnostics_tab_history, cleared.size)
        val showActive = tabs.selectedTabPosition != 1
        val faults = if (showActive) active else cleared
        val container = findViewById<LinearLayout>(R.id.containerFaults)
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        faults.forEach { container.addView(bind(inflater.inflate(R.layout.item_fault, container, false), it)) }
        findViewById<TextView>(R.id.tvFaultsEmpty).apply {
            visibility = if (faults.isEmpty()) View.VISIBLE else View.GONE
            setText(if (showActive) R.string.diagnostics_empty_active else R.string.diagnostics_empty_history)
        }
    }

    private fun bind(view: View, fault: VehicleDiagnosticEntity): View {
        val definition = FaultCatalog.get(fault.code)
        val isActive = fault.status == FaultStatus.ACTIVE
        val color = ContextCompat.getColor(this, if (isActive) HealthFormat.severityColor(definition?.severity) else R.color.ev_text_secondary)
        view.findViewById<View>(R.id.viewFaultDot).backgroundTintList = ColorStateList.valueOf(color)
        view.findViewById<TextView>(R.id.tvFaultSeverity).apply {
            text = definition?.let { getString(HealthFormat.severity(it.severity)) }.orEmpty()
            setTextColor(color)
        }
        view.findViewById<TextView>(R.id.tvFaultSystem).text =
            definition?.let { "${it.system.icon} ${getString(HealthFormat.system(it.system))}" }.orEmpty()
        view.findViewById<TextView>(R.id.tvFaultCode).text = fault.code
        view.findViewById<TextView>(R.id.tvFaultTitle).text = definition?.let { getString(it.title) } ?: fault.code
        view.findViewById<TextView>(R.id.tvFaultDetail).apply {
            text = HealthFormat.detail(context, fault)
            visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        }
        view.findViewById<TextView>(R.id.tvFaultWhen).text = if (isActive) {
            getString(R.string.diagnostics_detected, HealthFormat.relative(fault.detectedAt))
        } else {
            getString(R.string.diagnostics_cleared, HealthFormat.relative(fault.clearedAt ?: fault.detectedAt), fault.resolution.orEmpty())
        }
        view.findViewById<TextView>(R.id.tvFaultDescription).text = definition?.let { getString(it.description) }.orEmpty()
        // History cards stay short: what it was and how it was resolved
        val showAdvice = isActive && definition != null
        view.findViewById<View>(R.id.tvFaultAdviceLabel).visibility = if (showAdvice) View.VISIBLE else View.GONE
        view.findViewById<TextView>(R.id.tvFaultAdvice).apply {
            visibility = if (showAdvice) View.VISIBLE else View.GONE
            text = definition?.let { getString(it.advice) }.orEmpty()
        }
        view.findViewById<MaterialButton>(R.id.btnFaultAction).apply {
            visibility = if (showAdvice) View.VISIBLE else View.GONE
            if (definition != null) {
                setText(HealthFormat.action(definition.action))
                setOnClickListener { act(fault, definition) }
            }
        }
        return view
    }

    private fun act(fault: VehicleDiagnosticEntity, definition: FaultCatalog.Definition) {
        when (definition.action) {
            FaultAction.FIND_CHARGER -> startActivity(Intent(this, ChargingStationsActivity::class.java))
            FaultAction.INFLATE_TYRES -> resolve(fault, definition)
            FaultAction.MARK_SERVICED -> lifecycleScope.launch {
                val km = VehicleHealthState(this@DiagnosticsActivity).odometerKm
                MaterialAlertDialogBuilder(this@DiagnosticsActivity)
                    .setTitle(R.string.fault_serviced_confirm_title)
                    .setMessage(getString(R.string.fault_serviced_confirm_message,
                        UnitFormatter.formatDistance(km, SettingsRepository(this@DiagnosticsActivity).distanceUnit)))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.fault_serviced_confirm) { _, _ -> resolve(fault, definition) }
                    .show()
            }
            FaultAction.CLEAR_CODE -> MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.fault_clear_confirm_title, fault.code))
                .setMessage(R.string.fault_clear_confirm_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.fault_clear_confirm) { _, _ -> resolve(fault, definition) }
                .show()
        }
    }

    private fun resolve(fault: VehicleDiagnosticEntity, definition: FaultCatalog.Definition) {
        lifecycleScope.launch {
            if (VehicleHealthRepository.resolve(this@DiagnosticsActivity, fault.id)) {
                Snackbar.make(
                    findViewById(R.id.diagnosticsMain),
                    getString(R.string.fault_resolved_snackbar, getString(definition.title)),
                    Snackbar.LENGTH_SHORT
                ).show()
            }
        }
    }

    companion object {
        private const val STATE_TAB = "tab"
    }
}
