package com.example.evcarui

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.evcarui.settings.ChargingConnector
import com.example.evcarui.settings.DistanceUnit
import com.example.evcarui.settings.SettingsRepository
import com.example.evcarui.settings.PressureUnit
import com.example.evcarui.settings.TemperatureUnit
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch

/**
 * Application settings. Every change is saved immediately through
 * [SettingsRepository]; there is no Save button.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: SettingsRepository
    private lateinit var switchNotifications: MaterialSwitch

    /** True while code (not the user) is changing the notifications switch. */
    private var updatingNotificationSwitch = false

    /** Android 13+ asks the user before an app may post notifications. */
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            settings.notificationsEnabled = granted
            showNotificationsEnabled(granted)
            if (!granted) {
                Toast.makeText(this, R.string.settings_notifications_denied, Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.settingsMain).applySystemBarInsetsAsPadding()

        settings = SettingsRepository(this)

        setUpDarkMode()
        setUpDistanceUnit()
        setUpTemperatureUnit()
        setUpPressureUnit()
        setUpNotifications()
        setUpConnector()

        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        // The user may have revoked notification permission in system settings
        showNotificationsEnabled(NotificationHelper.canNotify(this))
    }

    /** Updates the switch without treating it as a user action. */
    private fun showNotificationsEnabled(enabled: Boolean) {
        updatingNotificationSwitch = true
        switchNotifications.isChecked = enabled
        updatingNotificationSwitch = false
    }

    private fun setUpDarkMode() {
        val switchDarkMode = findViewById<MaterialSwitch>(R.id.switchDarkMode)
        // Set the saved value before attaching the listener, so it does not fire
        switchDarkMode.isChecked = settings.darkModeEnabled
        switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked == settings.darkModeEnabled) return@setOnCheckedChangeListener
            settings.darkModeEnabled = isChecked
            settings.applyTheme() // recreates open screens with the new theme
        }
    }

    private fun setUpDistanceUnit() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.toggleDistanceUnit)
        group.check(
            when (settings.distanceUnit) {
                DistanceUnit.KM -> R.id.btnUnitKm
                DistanceUnit.MILES -> R.id.btnUnitMiles
            }
        )
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            settings.distanceUnit =
                if (checkedId == R.id.btnUnitMiles) DistanceUnit.MILES else DistanceUnit.KM
        }
    }

    private fun setUpTemperatureUnit() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.toggleTemperatureUnit)
        group.check(
            when (settings.temperatureUnit) {
                TemperatureUnit.CELSIUS -> R.id.btnUnitCelsius
                TemperatureUnit.FAHRENHEIT -> R.id.btnUnitFahrenheit
            }
        )
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            settings.temperatureUnit =
                if (checkedId == R.id.btnUnitFahrenheit) TemperatureUnit.FAHRENHEIT
                else TemperatureUnit.CELSIUS
        }
    }

    private fun setUpPressureUnit() {
        val group = findViewById<MaterialButtonToggleGroup>(R.id.togglePressureUnit)
        val buttons = mapOf(
            PressureUnit.BAR to R.id.btnUnitBar,
            PressureUnit.PSI to R.id.btnUnitPsi,
            PressureUnit.KPA to R.id.btnUnitKpa
        )
        group.check(buttons.getValue(settings.pressureUnit))
        group.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            settings.pressureUnit = buttons.entries.first { it.value == checkedId }.key
        }
    }

    private fun setUpNotifications() {
        switchNotifications = findViewById(R.id.switchNotifications)
        showNotificationsEnabled(NotificationHelper.canNotify(this))

        switchNotifications.setOnCheckedChangeListener { _, isChecked ->
            // Ignore changes made by code (onResume / permission result)
            if (updatingNotificationSwitch) return@setOnCheckedChangeListener

            if (isChecked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NotificationHelper.hasSystemPermission(this)
            ) {
                // Saved once the user answers the system dialog
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                settings.notificationsEnabled = isChecked
            }
        }
    }

    private fun setUpConnector() {
        val chipGroup = findViewById<ChipGroup>(R.id.chipGroupConnector)
        val saved = settings.preferredConnector

        // One chip per connector type, built from the enum so they always match
        for (connector in ChargingConnector.entries) {
            val chip = layoutInflater.inflate(R.layout.item_connector_chip, chipGroup, false) as Chip
            chip.id = View.generateViewId()
            chip.text = connector.displayName
            chip.tag = connector
            chipGroup.addView(chip)
            if (connector == saved) chip.isChecked = true
        }

        chipGroup.setOnCheckedStateChangeListener { group, checkedIds ->
            val chip = checkedIds.firstOrNull()?.let { group.findViewById<Chip>(it) }
                ?: return@setOnCheckedStateChangeListener
            settings.preferredConnector = chip.tag as ChargingConnector
        }
    }
}
