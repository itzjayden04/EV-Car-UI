package com.example.evcarui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.evcarui.charging.ChargingFormat
import com.example.evcarui.health.FaultCatalog
import com.example.evcarui.health.FaultSeverity
import com.example.evcarui.health.HealthRules
import com.example.evcarui.health.OverallHealth
import com.example.evcarui.health.VehicleHealthActivity
import com.example.evcarui.health.VehicleHealthRepository
import com.example.evcarui.charging.ChargingHistoryActivity
import com.example.evcarui.charging.ChargingSessionActivity
import com.example.evcarui.charging.ChargingSessionRepository
import com.example.evcarui.charging.ChargingStationsActivity
import com.example.evcarui.charging.DemoVehicle
import com.example.evcarui.charging.SessionStatus
import com.example.evcarui.data.ChargingSessionEntity
import com.example.evcarui.route.RoutePlannerActivity
import com.example.evcarui.route.SavedRoutesActivity
import com.example.evcarui.settings.SettingsRepository
import com.example.evcarui.settings.UnitFormatter
import com.google.android.material.button.MaterialButton
import com.google.android.material.navigation.NavigationView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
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
        findViewById<View>(R.id.cardFindChargers).setOnClickListener {
            open(ChargingStationsActivity::class.java)
        }

        // Shortcut card: Route Planner
        findViewById<View>(R.id.cardPlanTrip).setOnClickListener {
            open(RoutePlannerActivity::class.java)
        }

        // Shortcut card: Vehicle Health
        findViewById<View>(R.id.cardVehicleHealth).setOnClickListener {
            open(VehicleHealthActivity::class.java)
        }

        observeChargingSession()
        observeVehicleHealth()
    } // End of onCreate()

    override fun onResume() {
        super.onResume()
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
                R.id.nav_charging_history -> open(ChargingHistoryActivity::class.java)
                R.id.nav_route_planner -> open(RoutePlannerActivity::class.java)
                R.id.nav_saved_routes -> open(SavedRoutesActivity::class.java)
                R.id.nav_vehicle_health -> open(VehicleHealthActivity::class.java)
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

    /** Vehicle Health card subtitle: the worst active fault, or "All systems normal". */
    private fun observeVehicleHealth() {
        val status = findViewById<TextView>(R.id.tvDashboardHealth)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                VehicleHealthRepository.ensureSeeded(this@MainActivity)
                VehicleHealthRepository.observeActive(this@MainActivity).collect { faults ->
                    val severities = faults.mapNotNull { FaultCatalog.get(it.code)?.severity }
                    val issues = severities.count { it != FaultSeverity.INFO }
                    status.text = when (HealthRules.overall(severities)) {
                        OverallHealth.GOOD -> getString(R.string.health_overall_good)
                        OverallHealth.ATTENTION -> resources.getQuantityString(R.plurals.health_overall_attention, issues, issues)
                        OverallHealth.SERVICE -> resources.getQuantityString(R.plurals.health_overall_service, issues, issues)
                    }
                }
            }
        }
    }

    private fun open(screen: Class<*>) {
        startActivity(Intent(this, screen))
    }

    // ---------------------------------------------------------------------
    // Vehicle information
    // ---------------------------------------------------------------------

    /**
     * Battery, range and outside temperature, in the units chosen in Settings.
     * While charging, the battery rises live with the session.
     */
    private fun showVehicleInformation(batteryPercent: Double) {
        val shown = ChargingFormat.percent(batteryPercent)
        findViewById<TextView>(R.id.tvBatteryPercentage).text = getString(R.string.battery_percentage, shown)
        findViewById<ProgressBar>(R.id.pbBattery).progress = shown
        tvVehicleRange.text = getString(
            R.string.vehicle_range,
            UnitFormatter.formatDistance(DemoVehicle.FULL_RANGE_KM * batteryPercent / 100.0, settings.distanceUnit)
        )
        tvOutsideTemperature.text = getString(
            R.string.outside_temperature,
            UnitFormatter.formatTemperature(DEMO_OUTSIDE_TEMPERATURE_C, settings.temperatureUnit)
        )
    }

    // ---------------------------------------------------------------------
    // Active charging session
    // ---------------------------------------------------------------------

    /** Ticks every second while the dashboard is visible, so a running charge is shown live. */
    private fun observeChargingSession() {
        val ticker = flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(1_000L)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ChargingSessionRepository.observeActive(this@MainActivity)
                    .combine(ticker) { session, now -> session to now }
                    .collect { (session, now) ->
                        if (session != null && session.status != SessionStatus.COMPLETED) {
                            ChargingSessionRepository.sync(this@MainActivity, now)
                        }
                        val live = session?.takeIf { it.status == SessionStatus.CHARGING }
                            ?.let { ChargingSessionRepository.liveState(it, now)?.batteryPercent }
                        showVehicleInformation(live ?: vehicleState.batteryPercent)
                        showSessionCard(session, now)
                    }
            }
        }
    }

    private fun showSessionCard(session: ChargingSessionEntity?, now: Long) {
        val card = findViewById<View>(R.id.cardChargingSession)
        if (session == null) {
            card.visibility = View.GONE
            return
        }
        card.visibility = View.VISIBLE
        card.setOnClickListener { startActivity(ChargingSessionActivity.intent(this, session.id)) }

        val progress = findViewById<ProgressBar>(R.id.pbSessionCard)
        findViewById<TextView>(R.id.tvSessionCardSubtitle).text = "${session.stationName} · ${session.chargerLabel}"
        findViewById<TextView>(R.id.tvSessionCardTitle).text = when (session.status) {
            SessionStatus.RESERVED -> {
                progress.visibility = View.GONE
                val seconds = (((session.reservationExpiresAt ?: now) - now + 999) / 1000).coerceAtLeast(0)
                getString(
                    R.string.dashboard_session_reserved,
                    getString(R.string.session_countdown, (seconds / 60).toInt(), (seconds % 60).toInt())
                )
            }
            SessionStatus.CHARGING -> {
                val battery = ChargingSessionRepository.liveState(session, now)?.batteryPercent ?: 0.0
                progress.visibility = View.VISIBLE
                progress.progress = (battery * 10).toInt()
                getString(
                    R.string.dashboard_session_charging,
                    ChargingFormat.percent(battery), session.targetBatteryPercent ?: 100
                )
            }
            else -> {
                progress.visibility = View.GONE
                getString(R.string.dashboard_session_completed, ChargingFormat.price(session.total ?: 0.0))
            }
        }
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
        // Demonstration value (the temperature is not connected to a sensor)
        private const val DEMO_OUTSIDE_TEMPERATURE_C = 28.0

        private const val NOTIFICATION_ID_ALARM = 1001
    }
} // End of MainActivity
