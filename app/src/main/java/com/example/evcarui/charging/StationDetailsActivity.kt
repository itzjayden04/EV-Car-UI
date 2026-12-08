package com.example.evcarui.charging

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.evcarui.R
import com.example.evcarui.VehicleStateRepository
import com.example.evcarui.applySystemBarInsetsAsPadding
import com.example.evcarui.data.ChargingSessionEntity
import com.example.evcarui.data.ChargerEntity
import com.example.evcarui.settings.DistanceUnit
import com.example.evcarui.settings.SettingsRepository
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.util.Locale

/** Everything about one charging station: availability, chargers, prices, facilities. */
class StationDetailsActivity : AppCompatActivity() {

    private lateinit var distanceUnit: DistanceUnit
    private lateinit var userLocation: LatLng
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_station_details)
        findViewById<View>(R.id.stationDetailsMain).applySystemBarInsetsAsPadding()
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }

        val stationId = intent.getLongExtra(EXTRA_STATION_ID, -1L)
        userLocation = LatLng(
            intent.getDoubleExtra(EXTRA_LATITUDE, DemoStations.DEMO_LATITUDE),
            intent.getDoubleExtra(EXTRA_LONGITUDE, DemoStations.DEMO_LONGITUDE)
        )
        distanceUnit = SettingsRepository(this).distanceUnit

        val clock = flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(60_000L)
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    ChargingRepository.observeStation(this@StationDetailsActivity, stationId),
                    ChargingSessionRepository.observeActive(this@StationDetailsActivity),
                    clock
                ) { item, active, now ->
                    // No filter here: the details show every charger
                    item?.let {
                        StationSummaries.summarize(it, userLocation, StationFilter(), now, ChargingFormat.minuteOfDay(now))
                    }?.let { summary -> summary to active }
                }.collect { result ->
                        if (result == null) {
                            Toast.makeText(
                                this@StationDetailsActivity, R.string.station_not_found, Toast.LENGTH_SHORT
                            ).show()
                            finish()
                        } else {
                            render(result.first, result.second)
                        }
                    }
            }
        }
    }

    private fun render(summary: StationSummary, activeSession: ChargingSessionEntity?) {
        val station = summary.station

        findViewById<TextView>(R.id.tvDetailName).text = station.name
        findViewById<TextView>(R.id.tvDetailOperator).text = station.operatorName + " · " +
            getString(R.string.station_distance_away, ChargingFormat.distance(summary.distanceKm, distanceUnit))

        // Availability
        val statusColor = ContextCompat.getColor(this, ChargingFormat.colorFor(summary.availability))
        findViewById<View>(R.id.viewDetailStatusDot).backgroundTintList = ColorStateList.valueOf(statusColor)
        findViewById<TextView>(R.id.tvDetailAvailability).apply {
            text = ChargingFormat.availability(this@StationDetailsActivity, summary)
            setTextColor(statusColor)
        }
        val waitText = ChargingFormat.waitTime(this, summary.waitMinutes)
        val queue = station.queueLength
        findViewById<TextView>(R.id.tvDetailWait).apply {
            visibility = if (summary.availability == StationAvailability.UNAVAILABLE) View.GONE else View.VISIBLE
            text = if (queue > 0) waitText + " · " + resources.getQuantityString(R.plurals.station_queue, queue, queue)
            else waitText
        }
        findViewById<TextView>(R.id.tvDetailUpdated).text =
            getString(R.string.station_updated_at, ChargingFormat.time(this, station.availabilityUpdatedAt))

        renderChargers(summary.chargers, activeSession)
        renderSessionActions(summary, activeSession)

        // Information
        val hours = ChargingFormat.openingHours(this, station.opensAtMinute, station.closesAtMinute)
        findViewById<TextView>(R.id.tvDetailHours).text = if (station.opensAtMinute == null) hours
        else hours + " · " + getString(if (summary.isOpenNow) R.string.station_open_now else R.string.station_closed_now)

        val maxPrice = summary.chargers.maxOf { it.pricePerKwh }
        findViewById<TextView>(R.id.tvDetailPrice).text = if (maxPrice == summary.minPricePerKwh)
            getString(R.string.station_price_single, ChargingFormat.price(maxPrice))
        else getString(
            R.string.station_price_range,
            ChargingFormat.price(summary.minPricePerKwh), ChargingFormat.price(maxPrice)
        )

        findViewById<TextView>(R.id.tvDetailSpeed).text =
            getString(R.string.station_up_to_power, ChargingFormat.power(summary.maxPowerKw)) + " · " +
            summary.levels.joinToString(", ") { it.displayName }
        findViewById<TextView>(R.id.tvDetailAddress).text = station.address

        renderFacilities(station.facilities)
        renderNearby(station.nearbyPlaces)

        findViewById<MaterialButton>(R.id.btnNavigate).setOnClickListener {
            openDirections(station.latitude, station.longitude, station.name)
        }
    }

    private fun renderChargers(chargers: List<ChargerEntity>, activeSession: ChargingSessionEntity?) {
        val container = findViewById<LinearLayout>(R.id.containerChargers)
        container.removeAllViews()
        chargers.forEachIndexed { index, charger ->
            if (index > 0) container.addView(divider(container))
            val row = layoutInflater.inflate(R.layout.item_charger, container, false)
            val level = ChargingLevel.of(charger.connector, charger.powerKw)

            row.findViewById<TextView>(R.id.tvChargerTitle).text =
                "${charger.connector.displayName} · ${ChargingFormat.power(charger.powerKw)} kW"
            row.findViewById<TextView>(R.id.tvChargerSubtitle).text =
                "${charger.label} · ${level.displayName} · RM ${ChargingFormat.price(charger.pricePerKwh)}/kWh"

            row.findViewById<TextView>(R.id.tvChargerStatus).apply {
                setText(
                    when (charger.status) {
                        ChargerStatus.AVAILABLE -> R.string.station_charger_status_available
                        ChargerStatus.OCCUPIED -> R.string.station_charger_status_occupied
                        ChargerStatus.OUT_OF_SERVICE -> R.string.station_charger_status_out_of_service
                    }
                )
                setTextColor(ContextCompat.getColor(this@StationDetailsActivity, ChargingFormat.colorFor(charger.status)))
            }

            val freeAt = row.findViewById<TextView>(R.id.tvChargerFreeAt)
            val until = charger.occupiedUntilMillis
            val yours = activeSession?.takeIf {
                it.chargerId == charger.id &&
                    (it.status == SessionStatus.RESERVED || it.status == SessionStatus.CHARGING)
            }
            if (yours != null) {
                // The user's own charger: say so instead of "In use"
                row.findViewById<TextView>(R.id.tvChargerStatus).apply {
                    setText(
                        if (yours.status == SessionStatus.RESERVED) R.string.station_charger_yours_reserved
                        else R.string.station_charger_yours_charging
                    )
                    setTextColor(ContextCompat.getColor(this@StationDetailsActivity, R.color.ev_purple))
                }
                freeAt.visibility = View.GONE
            } else if (charger.status == ChargerStatus.OCCUPIED && until != null) {
                freeAt.visibility = View.VISIBLE
                freeAt.text = getString(R.string.station_charger_free_at, ChargingFormat.time(this, until))
            } else {
                freeAt.visibility = View.GONE
            }
            container.addView(row)
        }
    }

    /** Reserve / Start charging buttons, or a shortcut to the session already in progress. */
    private fun renderSessionActions(summary: StationSummary, activeSession: ChargingSessionEntity?) {
        val actions = findViewById<View>(R.id.groupSessionActions)
        val viewSession = findViewById<MaterialButton>(R.id.btnViewSession)
        val hint = findViewById<TextView>(R.id.tvSessionHint)

        if (activeSession != null) {
            actions.visibility = View.GONE
            viewSession.visibility = View.VISIBLE
            viewSession.setOnClickListener {
                startActivity(ChargingSessionActivity.intent(this, activeSession.id))
            }
            hint.text = if (activeSession.stationId == summary.station.id) getString(R.string.station_session_here)
            else getString(R.string.station_session_elsewhere, activeSession.stationName)
            return
        }

        val free = summary.chargers.filter { it.status == ChargerStatus.AVAILABLE }
        val canStart = free.isNotEmpty() && summary.isOpenNow
        actions.visibility = View.VISIBLE
        viewSession.visibility = View.GONE
        hint.text = if (canStart)
            getString(R.string.station_reserve_hint, ChargingFormat.price(PaymentCalculator.RESERVATION_FEE_RM))
        else if (!summary.isOpenNow) getString(R.string.station_closed_now)
        else getString(R.string.station_no_free_chargers)

        findViewById<MaterialButton>(R.id.btnReserve).apply {
            isEnabled = canStart
            setOnClickListener {
                SessionDialogs.pickCharger(this@StationDetailsActivity, free) { charger ->
                    perform { ChargingSessionRepository.reserve(this@StationDetailsActivity, charger.id) }
                }
            }
        }
        findViewById<MaterialButton>(R.id.btnStartCharging).apply {
            isEnabled = canStart
            setOnClickListener {
                SessionDialogs.pickCharger(this@StationDetailsActivity, free) { charger ->
                    val battery = VehicleStateRepository(this@StationDetailsActivity).batteryPercent
                    SessionDialogs.pickTarget(this@StationDetailsActivity, battery) { target ->
                        perform {
                            ChargingSessionRepository.startCharging(this@StationDetailsActivity, charger.id, target)
                        }
                    }
                }
            }
        }
    }

    /** Runs a session action, then opens the session screen or explains why it failed. */
    private fun perform(action: suspend () -> SessionResult) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            try {
                when (val result = action()) {
                    is SessionResult.Success ->
                        startActivity(ChargingSessionActivity.intent(this@StationDetailsActivity, result.sessionId))
                    is SessionResult.Failure ->
                        Toast.makeText(this@StationDetailsActivity, result.message, Toast.LENGTH_LONG).show()
                }
            } finally {
                busy = false
            }
        }
    }

    private fun renderFacilities(facilities: List<String>) {
        val group = findViewById<ChipGroup>(R.id.chipGroupFacilities)
        group.removeAllViews()
        facilities.forEach { facility ->
            val chip = layoutInflater.inflate(R.layout.item_facility_chip, group, false) as Chip
            chip.text = facility
            group.addView(chip)
        }
    }

    private fun renderNearby(places: List<String>) {
        val container = findViewById<LinearLayout>(R.id.containerNearby)
        container.removeAllViews()
        places.forEach { encoded ->
            // Stored as "Name|Type|metres"
            val parts = encoded.split("|")
            if (parts.size < 3) return@forEach
            val km = (parts[2].toDoubleOrNull() ?: 0.0) / 1000.0
            val row = layoutInflater.inflate(R.layout.item_nearby_place, container, false)
            row.findViewById<TextView>(R.id.tvPlaceName).text = parts[0]
            row.findViewById<TextView>(R.id.tvPlaceDetail).text = getString(
                R.string.station_place_distance, parts[1], ChargingFormat.distance(km, distanceUnit)
            )
            container.addView(row)
        }
    }

    /** Opens the user's maps app (Google Maps, Waze, ...) at the station. */
    private fun openDirections(latitude: Double, longitude: Double, name: String) {
        val coordinates = String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
        val uri = Uri.parse("geo:$coordinates?q=$coordinates(${Uri.encode(name)})")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.station_no_maps_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun divider(parent: ViewGroup): View =
        layoutInflater.inflate(R.layout.item_divider, parent, false)

    companion object {
        private const val EXTRA_STATION_ID = "station_id"
        private const val EXTRA_LATITUDE = "latitude"
        private const val EXTRA_LONGITUDE = "longitude"

        fun intent(context: Context, stationId: Long, from: LatLng): Intent =
            Intent(context, StationDetailsActivity::class.java)
                .putExtra(EXTRA_STATION_ID, stationId)
                .putExtra(EXTRA_LATITUDE, from.latitude)
                .putExtra(EXTRA_LONGITUDE, from.longitude)
    }
}
