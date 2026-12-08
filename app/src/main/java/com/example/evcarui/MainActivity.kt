package com.example.evcarui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import com.example.evcarui.charging.ChargingStationsActivity
import com.example.evcarui.settings.SettingsRepository
import com.example.evcarui.settings.UnitFormatter
import com.google.android.material.button.MaterialButton
import com.google.android.material.navigation.NavigationView
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var settings: SettingsRepository
    private lateinit var vehicleState: VehicleStateRepository

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navigationView: NavigationView
    private lateinit var tvVehicleRange: TextView
    private lateinit var tvOutsideTemperature: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        settings = SettingsRepository(this)
        vehicleState = VehicleStateRepository(this)

        tvVehicleRange = findViewById(R.id.tvVehicleRange)
        tvOutsideTemperature = findViewById(R.id.tvOutsideTemperature)

        setUpNavigationDrawer()

        // Handle system bars
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setUpVehicleControls()

        // Shortcut card: Charging Stations
        findViewById<android.view.View>(R.id.cardFindChargers).setOnClickListener {
            open(ChargingStationsActivity::class.java)
        }
    } // End of onCreate()

    override fun onResume() {
        super.onResume()
        // Units may have been changed in Settings while this screen was hidden
        showVehicleInformation()
        navigationView.setCheckedItem(R.id.nav_dashboard)
    }

    // ---------------------------------------------------------------------
    // Navigation drawer
    // ---------------------------------------------------------------------

    private fun setUpNavigationDrawer() {
        drawerLayout = findViewById(R.id.drawerLayout)
        navigationView = findViewById(R.id.navigationView)

        // Hamburger Menu Button
        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }

        navigationView.setNavigationItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_dashboard -> Unit // already here
                R.id.nav_charging -> open(ChargingStationsActivity::class.java)
                R.id.nav_activity -> open(ActivityLogsActivity::class.java)
                R.id.nav_settings -> open(SettingsActivity::class.java)
                R.id.nav_about -> open(AboutActivity::class.java)
            }
            drawerLayout.closeDrawer(GravityCompat.START)
            true
        }

        // System Back closes the drawer first instead of leaving the app
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })
    }

    private fun open(screen: Class<*>) {
        startActivity(Intent(this, screen))
    }

    // ---------------------------------------------------------------------
    // Vehicle information
    // ---------------------------------------------------------------------

    /** Shows range and outside temperature in the units chosen in Settings. */
    private fun showVehicleInformation() {
        tvVehicleRange.text = getString(
            R.string.vehicle_range,
            UnitFormatter.formatDistance(DEMO_RANGE_KM, settings.distanceUnit)
        )
        tvOutsideTemperature.text = getString(
            R.string.outside_temperature,
            UnitFormatter.formatTemperature(DEMO_OUTSIDE_TEMPERATURE_C, settings.temperatureUnit)
        )
    }

    // ---------------------------------------------------------------------
    // Vehicle controls
    // ---------------------------------------------------------------------

    private fun setUpVehicleControls() {
        val btnEngine = findViewById<MaterialButton>(R.id.btnEngine)
        val btnTrunk = findViewById<MaterialButton>(R.id.btnTrunk)
        val btnAlarm = findViewById<MaterialButton>(R.id.btnAlarm)
        val btnLock = findViewById<MaterialButton>(R.id.btnLock)

        // Restore the saved states so the buttons match the activity log
        updateButtonAppearance(btnEngine, vehicleState.engineOn)
        updateButtonAppearance(btnTrunk, vehicleState.trunkOpen)
        updateButtonAppearance(btnAlarm, vehicleState.alarmOn)
        updateButtonAppearance(btnLock, vehicleState.vehicleLocked)

        // Engine Button
        btnEngine.setOnClickListener {
            val engineOn = !vehicleState.engineOn
            vehicleState.engineOn = engineOn
            updateButtonAppearance(btnEngine, engineOn)
            recordActivity(
                icon = "⚡",
                message = if (engineOn) "Engine activated" else "Engine deactivated",
                status = if (engineOn) "Activated" else "Deactivated"
            )
        }

        // Trunk Button
        btnTrunk.setOnClickListener {
            val trunkOpen = !vehicleState.trunkOpen
            vehicleState.trunkOpen = trunkOpen
            updateButtonAppearance(btnTrunk, trunkOpen)
            recordActivity(
                icon = "🚗",
                message = if (trunkOpen) "Trunk opened" else "Trunk closed",
                status = if (trunkOpen) "Opened" else "Closed"
            )
        }

        // Alarm Button
        btnAlarm.setOnClickListener {
            val alarmOn = !vehicleState.alarmOn
            vehicleState.alarmOn = alarmOn
            updateButtonAppearance(btnAlarm, alarmOn)
            recordActivity(
                icon = "🔔",
                message = if (alarmOn) "Alarm activated" else "Alarm deactivated",
                status = if (alarmOn) "Activated" else "Deactivated"
            )
            if (alarmOn) {
                // Only shown if Notifications are enabled in Settings
                NotificationHelper.notify(
                    context = this,
                    id = NOTIFICATION_ID_ALARM,
                    title = getString(R.string.notification_alarm_title),
                    message = getString(
                        R.string.notification_alarm_message,
                        getString(R.string.vehicle_name)
                    )
                )
            }
        }

        // Lock Button
        btnLock.setOnClickListener {
            val vehicleLocked = !vehicleState.vehicleLocked
            vehicleState.vehicleLocked = vehicleLocked
            updateButtonAppearance(btnLock, vehicleLocked)
            recordActivity(
                icon = if (vehicleLocked) "🔒" else "🔓",
                message = if (vehicleLocked) "Vehicle locked" else "Vehicle unlocked",
                status = if (vehicleLocked) "Locked" else "Unlocked"
            )
        }
    }

    /** Saves the action to the activity log (Room, background thread) and confirms it. */
    private fun recordActivity(icon: String, message: String, status: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

        lifecycleScope.launch {
            try {
                ActivityLogRepository.addLog(
                    context = this@MainActivity,
                    icon = icon,
                    activityName = message,
                    activityStatus = status
                )
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, R.string.log_save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Update button appearance according to its state
    private fun updateButtonAppearance(button: MaterialButton, isActive: Boolean) {
        val purple = ContextCompat.getColor(this, R.color.ev_purple)
        val surface = ContextCompat.getColor(this, R.color.ev_surface)
        val onPurple = ContextCompat.getColor(this, R.color.ev_on_purple)

        val backgroundColor = if (isActive) purple else surface
        val contentColor = if (isActive) onPurple else purple

        button.backgroundTintList = ColorStateList.valueOf(backgroundColor)
        button.iconTint = ColorStateList.valueOf(contentColor)
        button.setTextColor(contentColor)
    }

    companion object {
        // Demonstration values until real vehicle data is connected
        private const val DEMO_RANGE_KM = 320.0
        private const val DEMO_OUTSIDE_TEMPERATURE_C = 28.0

        private const val NOTIFICATION_ID_ALARM = 1001
    }
} // End of MainActivity
