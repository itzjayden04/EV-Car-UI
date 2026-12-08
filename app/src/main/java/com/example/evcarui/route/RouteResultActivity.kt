package com.example.evcarui.route

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.evcarui.R
import com.example.evcarui.charging.ChargingFormat
import com.example.evcarui.charging.LatLng
import com.example.evcarui.charging.MapSupport
import com.example.evcarui.charging.StationDetailsActivity
import com.example.evcarui.settings.DistanceUnit
import com.example.evcarui.settings.SettingsRepository
import com.example.evcarui.settings.UnitFormatter
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline as MapPolyline
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The planned trip: route on a map, summary, the conditions used for the estimate,
 * charging stops with pit stops and other chargers, navigation, and saving the route.
 */
class RouteResultActivity : AppCompatActivity() {

    private val viewModel: RouteResultViewModel by viewModels()
    private lateinit var mapView: MapView
    private lateinit var unit: DistanceUnit

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapSupport.configure(this)
        setContentView(R.layout.activity_route_result)
        applyInsets()
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<MaterialButton>(R.id.btnRetry).setOnClickListener { viewModel.retry() }

        unit = SettingsRepository(this).distanceUnit
        mapView = findViewById(R.id.routeMap)
        MapSupport.setUp(mapView)
        mapView.controller.setZoom(7.0)
        mapView.controller.setCenter(GeoPoint(4.0, 101.8))

        val request = RouteRequest.from(intent)
        if (request == null) {
            finish()
            return
        }
        viewModel.load(request)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect { render(it) } }
                launch { viewModel.savedRoute.collect { renderSaveButton() } }
                launch {
                    viewModel.saved.collect {
                        Snackbar.make(findViewById(R.id.routeResultMain), R.string.route_saved_snackbar, Snackbar.LENGTH_LONG)
                            .setAction(R.string.route_saved_view) { openSavedRoutes() }
                            .show()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        mapView.onPause()
        super.onPause()
    }

    /** The map goes under the status bar; the back button and content keep clear of the bars. */
    private fun applyInsets() {
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.routeResultMain)) { _, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            (findViewById<View>(R.id.btnBack).layoutParams as android.view.ViewGroup.MarginLayoutParams).topMargin =
                bars.top + resources.getDimensionPixelSize(R.dimen.route_back_margin)
            findViewById<View>(R.id.scrollRoute).setPadding(0, 0, 0, bars.bottom)
            findViewById<View>(R.id.groupRouteStatus).setPadding(0, 0, 0, bars.bottom)
            insets
        }
    }

    private fun render(state: RouteResultState) {
        val loading = state is RouteResultState.Loading
        findViewById<View>(R.id.groupRouteStatus).visibility = if (state is RouteResultState.Ready) View.GONE else View.VISIBLE
        findViewById<View>(R.id.scrollRoute).visibility = if (state is RouteResultState.Ready) View.VISIBLE else View.GONE
        findViewById<View>(R.id.pbRoute).visibility = if (loading) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btnRetry).visibility = if (state is RouteResultState.Error) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.tvRouteStatus).setText(
            if (state is RouteResultState.Error) R.string.route_error else R.string.route_calculating
        )
        if (state is RouteResultState.Ready) {
            renderSummary(state)
            renderConditions(state)
            renderJourney(state)
            renderMap(state)
            renderSaveButton()
        }
    }

    // ---------------------------------------------------------------------
    // Saving
    // ---------------------------------------------------------------------

    /** "Save route", or once saved, the saved name and a way to the list. */
    private fun renderSaveButton() {
        val button = findViewById<MaterialButton>(R.id.btnSaveRoute)
        val ready = viewModel.state.value as? RouteResultState.Ready
        button.isEnabled = ready != null
        val saved = viewModel.savedRoute.value
        if (saved != null) {
            button.text = getString(R.string.route_saved, saved.name)
            button.setOnClickListener { openSavedRoutes() }
        } else {
            button.setText(R.string.route_save)
            button.setOnClickListener { ready?.let { showSaveDialog(it) } }
        }
    }

    private fun showSaveDialog(state: RouteResultState.Ready) {
        val view = layoutInflater.inflate(R.layout.dialog_route_name, null)
        val layout = view.findViewById<TextInputLayout>(R.id.tilRouteName)
        val input = view.findViewById<TextInputEditText>(R.id.etRouteName)
        input.setText(SavedRouteRepository.defaultName(state.start, state.request))
        input.selectAll()
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.route_save_title)
            .setView(view)
            .setPositiveButton(R.string.route_save_confirm, null)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        // Checked here rather than in the default listener, so an empty name keeps the dialog open
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val name = input.text?.toString().orEmpty().trim()
            if (name.isEmpty()) {
                layout.error = getString(R.string.route_name_required)
            } else {
                viewModel.save(name)
                dialog.dismiss()
            }
        }
    }

    private fun openSavedRoutes() = startActivity(Intent(this, SavedRoutesActivity::class.java))

    // ---------------------------------------------------------------------
    // Conditions
    // ---------------------------------------------------------------------

    private fun renderConditions(state: RouteResultState.Ready) {
        val container = findViewById<LinearLayout>(R.id.containerConditions)
        container.removeAllViews()
        val c = state.plan.conditions ?: return
        fun add(icon: String, title: Int, detail: String) =
            container.addView(point(icon, getString(title), detail, container))

        add("🕒", R.string.route_cond_departure_title, RoutePlannerActivity.departureLabel(this, c.departureMillis))
        add("🌦", R.string.route_cond_weather_title, weatherText(c))
        add("⛰", R.string.route_cond_hills_title, hillsText(c))
        add("🚦", R.string.route_cond_traffic_title, trafficText(c))
        add(
            "🔋", R.string.route_cond_energy_title,
            getString(R.string.route_cond_energy, String.format(Locale.getDefault(), "%.1f", c.totalKwh), signedPercent(c.totalKwh - c.baseKwh, c.baseKwh))
        )
    }

    private fun weatherText(c: ConditionsSummary): String {
        if (!c.hasWeather) return getString(R.string.route_cond_weather_none)
        val low = c.weather.minOf { it.temperatureC }.roundToInt()
        val high = c.weather.maxOf { it.temperatureC }.roundToInt()
        val parts = mutableListOf(
            if (low == high) getString(R.string.route_cond_weather_single, low.toString())
            else getString(R.string.route_cond_weather, low.toString(), high.toString())
        )
        c.weather.firstOrNull { it.isRaining }?.let {
            val total = c.weather.maxOf { w -> w.alongKm }
            parts.add(
                when {
                    it.alongKm < RAIN_NEAR_END_KM -> getString(R.string.route_cond_rain_start)
                    it.alongKm > total - RAIN_NEAR_END_KM -> getString(R.string.route_cond_rain_destination)
                    else -> getString(R.string.route_cond_rain, UnitFormatter.formatDistance(it.alongKm, unit))
                }
            )
        }
        val headwind = c.weather.maxOf { it.headwindKmh }
        when {
            headwind >= WIND_WORTH_MENTIONING_KMH ->
                parts.add(getString(R.string.route_cond_headwind, headwind.roundToInt().toString()))
            c.weather.minOf { it.headwindKmh } <= -WIND_WORTH_MENTIONING_KMH ->
                parts.add(getString(R.string.route_cond_tailwind))
        }
        parts.add(getString(R.string.route_cond_effect, signedPercent(c.weatherKwh, c.baseKwh)))
        return parts.joinToString(" · ")
    }

    private fun hillsText(c: ConditionsSummary): String {
        if (!c.hasElevation) return getString(R.string.route_cond_hills_none)
        return getString(
            R.string.route_cond_hills,
            height(c.climbMetres), height(c.descentMetres), height(c.highestMetres ?: 0.0),
            UnitFormatter.formatDistance(c.highestAtKm ?: 0.0, unit)
        ) + " · " + getString(R.string.route_cond_effect, signedPercent(c.elevationKwh, c.baseKwh))
    }

    private fun trafficText(c: ConditionsSummary): String {
        val text = when {
            c.trafficMinutes < 1.0 -> getString(R.string.route_cond_traffic_none)
            c.busiestArea != null ->
                getString(R.string.route_cond_traffic, ChargingFormat.duration(this, c.trafficMinutes), c.busiestArea)
            else -> getString(R.string.route_cond_traffic_highway, ChargingFormat.duration(this, c.trafficMinutes))
        }
        return text + ". " + getString(R.string.route_cond_traffic_note)
    }

    /** Heights follow the distance unit: metres, or feet with miles. */
    private fun height(metres: Double): String =
        if (unit == DistanceUnit.MILES) getString(R.string.route_feet, (metres * 3.28084).roundToInt())
        else getString(R.string.route_metres, metres.roundToInt())

    /** "+4%", "−2%" or "±0%" of [base]. */
    private fun signedPercent(change: Double, base: Double): String {
        val percent = if (base > 0) (change / base * 100).roundToInt() else 0
        return when {
            percent > 0 -> "+$percent%"
            percent < 0 -> "−${-percent}%"
            else -> "±0%"
        }
    }

    private fun renderSummary(state: RouteResultState.Ready) {
        val plan = state.plan
        val request = state.request
        findViewById<TextView>(R.id.tvRouteTitle).text =
            getString(R.string.route_result_title, state.start.name, request.to.name)
        findViewById<TextView>(R.id.tvRouteVehicle).text = getString(
            R.string.route_result_vehicle, request.vehicle.displayName, request.batteryPercent, request.reservePercent
        )
        findViewById<TextView>(R.id.tvRouteSource).setText(
            if (plan.geometry.source == RouteSource.ONLINE) R.string.route_source_online else R.string.route_source_offline
        )
        findViewById<TextView>(R.id.tvRouteMode).text = getString(
            R.string.route_optimised_for,
            getString(
                when (plan.optimisedFor) {
                    OptimiseFor.FASTEST -> R.string.route_optimise_fastest
                    OptimiseFor.FEWEST_STOPS -> R.string.route_optimise_fewest
                    OptimiseFor.CHEAPEST -> R.string.route_optimise_cheapest
                }
            )
        )
        findViewById<View>(R.id.tvRouteLocationNote).visibility = if (state.usedFallbackLocation) View.VISIBLE else View.GONE

        findViewById<TextView>(R.id.tvStatDistance).text = UnitFormatter.formatDistance(plan.distanceKm, unit)
        // An incomplete plan has no meaningful arrival time or battery
        val complete = plan.problem == null
        findViewById<TextView>(R.id.tvStatTime).text =
            if (complete) ChargingFormat.duration(this, plan.totalMinutes) else getString(R.string.route_not_available)
        findViewById<TextView>(R.id.tvStatStops).text = if (plan.stops.isEmpty()) "0"
        else getString(R.string.route_stop_count, plan.stops.size, ChargingFormat.duration(this, plan.chargingMinutes))
        findViewById<TextView>(R.id.tvStatArrival).text =
            if (complete) getString(R.string.session_target_option, percent(plan.arrivalPercent))
            else getString(R.string.route_not_available)
        findViewById<TextView>(R.id.tvRouteBreakdown).text = if (plan.stops.isEmpty())
            getString(R.string.route_breakdown_no_stops, ChargingFormat.duration(this, plan.drivingMinutes))
        else getString(
            R.string.route_breakdown,
            ChargingFormat.duration(this, plan.drivingMinutes),
            ChargingFormat.duration(this, plan.chargingMinutes),
            ChargingFormat.price(plan.chargingCostRm)
        )

        findViewById<TextView>(R.id.tvRouteProblem).apply {
            visibility = if (plan.problem == null) View.GONE else View.VISIBLE
            text = when (plan.problem) {
                PlanProblem.START_BELOW_RESERVE -> getString(R.string.route_problem_reserve)
                PlanProblem.NO_REACHABLE_CHARGER -> getString(
                    R.string.route_problem_unreachable, UnitFormatter.formatDistance(plan.problemAtKm ?: 0.0, unit)
                )
                null -> ""
            }
        }
        // Navigation only makes sense for a plan that reaches the destination
        findViewById<MaterialButton>(R.id.btnOpenMaps).apply {
            isEnabled = plan.problem == null
            setOnClickListener { openInMaps(state) }
        }
    }

    private fun renderJourney(state: RouteResultState.Ready) {
        val container = findViewById<LinearLayout>(R.id.containerJourney)
        container.removeAllViews()
        val plan = state.plan

        container.addView(point("🚗", state.start.name, getString(R.string.route_depart, clock(state, 0.0))))
        plan.stops.forEachIndexed { index, stop -> container.addView(stopView(state, index, stop)) }
        if (plan.problem == null) {
            container.addView(
                point(
                    "🏁", state.request.to.name,
                    getString(R.string.route_arrive_battery, getString(R.string.route_arrive, clock(state, plan.totalMinutes)), percent(plan.arrivalPercent))
                )
            )
        }
    }

    private fun point(
        icon: String,
        title: String,
        detail: String,
        parent: LinearLayout = findViewById(R.id.containerJourney)
    ): View {
        val view = layoutInflater.inflate(R.layout.item_route_point, parent, false)
        view.findViewById<TextView>(R.id.tvPointIcon).text = icon
        view.findViewById<TextView>(R.id.tvPointTitle).text = title
        view.findViewById<TextView>(R.id.tvPointDetail).text = detail
        return view
    }

    private fun stopView(state: RouteResultState.Ready, index: Int, stop: RouteStop): View {
        val view = layoutInflater.inflate(R.layout.item_route_stop, findViewById(R.id.containerJourney), false)
        view.findViewById<TextView>(R.id.tvStopNumber).text = String.format(Locale.getDefault(), "%d", index + 1)
        view.findViewById<TextView>(R.id.tvStopName).text = stop.stationName

        var position = getString(
            R.string.route_stop_position,
            UnitFormatter.formatDistance(stop.alongKm, unit), clock(state, stop.arriveAfterMinutes)
        )
        if (stop.detourKm >= 0.5) {
            position += " · " + getString(R.string.route_stop_detour, UnitFormatter.formatShortDistance(stop.detourKm, unit))
        }
        view.findViewById<TextView>(R.id.tvStopPosition).text = position
        view.findViewById<TextView>(R.id.tvStopBattery).text =
            getString(R.string.route_stop_battery, percent(stop.arrivePercent), percent(stop.departPercent))
        view.findViewById<TextView>(R.id.tvStopTimeCost).text = getString(
            R.string.route_stop_time_cost, ChargingFormat.duration(this, stop.chargeMinutes), ChargingFormat.price(stop.costRm)
        )
        view.findViewById<TextView>(R.id.tvStopCharger).text = getString(
            R.string.route_stop_charger,
            stop.connector.displayName, ChargingFormat.power(stop.chargerKw), stop.chargerLabel,
            ChargingFormat.power(stop.effectiveKw)
        )
        // One line per charger, under a heading
        val alternatives = buildString {
            append(getString(R.string.route_stop_alternatives))
            stop.alternatives.forEach {
                append('\n')
                append(
                    getString(
                        R.string.route_stop_alternative, it.connector.displayName, ChargingFormat.power(it.chargerKw),
                        ChargingFormat.duration(this@RouteResultActivity, it.minutes), ChargingFormat.price(it.costRm)
                    )
                )
            }
        }
        view.findViewById<TextView>(R.id.tvStopAlternatives).apply {
            visibility = if (stop.alternatives.isEmpty()) View.GONE else View.VISIBLE
            text = alternatives
        }
        view.findViewById<TextView>(R.id.tvStopPitStops).text = pitStopText(stop)
        view.setOnClickListener {
            startActivity(StationDetailsActivity.intent(this, stop.stationId, state.start.position))
        }
        return view
    }

    /** "🍽 Medan Selera Tapah (60 m)" lines, then useful facilities such as restrooms. */
    private fun pitStopText(stop: RouteStop): String {
        val places = stop.pitStops.map { getString(R.string.route_pit_stop, iconFor(it.type), it.name, walkingDistance(it.metres)) }
        val facilities = stop.facilities.mapNotNull { facility ->
            when (facility) {
                "Restroom" -> "🚻 Restroom"
                "Surau" -> "🕌 Surau"
                "Wi-Fi" -> "📶 Wi-Fi"
                else -> null
            }
        }
        return (places + facilities.joinToString("   ").takeIf { it.isNotEmpty() }).filterNotNull().joinToString("\n")
    }

    /** Short walking distances read better in metres (or feet) than as "0.1 km". */
    private fun walkingDistance(metres: Int): String = when {
        metres >= 1000 -> UnitFormatter.formatShortDistance(metres / 1000.0, unit)
        unit == DistanceUnit.MILES -> getString(R.string.route_feet, (metres * 3.28084 / 10).toInt() * 10)
        else -> getString(R.string.route_metres, metres)
    }

    private fun iconFor(type: String): String = when (type) {
        "Restaurant", "Food court" -> "🍽"
        "Café" -> "☕"
        "Hotel" -> "🏨"
        "Convenience store" -> "🏪"
        else -> "📍"
    }

    // ---------------------------------------------------------------------
    // Map
    // ---------------------------------------------------------------------

    private fun renderMap(state: RouteResultState.Ready) {
        val plan = state.plan
        val points = plan.geometry.points.map { GeoPoint(it.latitude, it.longitude) }
        mapView.overlays.clear()

        mapView.overlays.add(MapPolyline(mapView).apply {
            setPoints(points)
            outlinePaint.color = ContextCompat.getColor(this@RouteResultActivity, R.color.ev_purple)
            outlinePaint.strokeWidth = 10f
            outlinePaint.strokeCap = Paint.Cap.ROUND
        })
        plan.stops.forEach { stop ->
            mapView.overlays.add(Marker(mapView).apply {
                position = GeoPoint(stop.latitude, stop.longitude)
                icon = ContextCompat.getDrawable(this@RouteResultActivity, R.drawable.ic_map_pin_available)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = stop.stationName
            })
        }
        mapView.overlays.add(Marker(mapView).apply {
            position = GeoPoint(state.request.to.latitude, state.request.to.longitude)
            icon = ContextCompat.getDrawable(this@RouteResultActivity, R.drawable.ic_map_pin_destination)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = state.request.to.name
        })
        mapView.overlays.add(Marker(mapView).apply {
            position = GeoPoint(state.start.latitude, state.start.longitude)
            icon = ContextCompat.getDrawable(this@RouteResultActivity, R.drawable.bg_user_location)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            title = state.start.name
        })

        val box = BoundingBox.fromGeoPoints(points)
        val padding = resources.getDimensionPixelSize(R.dimen.route_map_padding)
        if (mapView.width > 0) mapView.zoomToBoundingBox(box, false, padding)
        else mapView.addOnFirstLayoutListener { _, _, _, _, _ -> mapView.zoomToBoundingBox(box, false, padding) }
        mapView.invalidate()
    }

    /** Google Maps directions with the charging stops as waypoints (app if installed, else browser). */
    private fun openInMaps(state: RouteResultState.Ready) {
        fun coordinates(p: LatLng) = String.format(Locale.US, "%.6f,%.6f", p.latitude, p.longitude)
        val builder = "https://www.google.com/maps/dir/".toUri().buildUpon()
            .appendQueryParameter("api", "1")
            .appendQueryParameter("origin", coordinates(state.start.position))
            .appendQueryParameter("destination", coordinates(state.request.to.position))
            .appendQueryParameter("travelmode", "driving")
        val waypoints = state.plan.stops.take(9).joinToString("|") { coordinates(LatLng(it.latitude, it.longitude)) }
        if (waypoints.isNotEmpty()) builder.appendQueryParameter("waypoints", waypoints)
        try {
            startActivity(Intent(Intent.ACTION_VIEW, builder.build()))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.route_no_maps_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun clock(state: RouteResultState.Ready, minutesAfterDeparture: Double): String =
        ChargingFormat.time(this, state.departureMillis + (minutesAfterDeparture * 60_000).toLong())

    /** Battery shown rounded down, so the display never promises more than planned. */
    private fun percent(value: Double): Int = floor(value + 1e-6).toInt().coerceIn(0, 100)

    private companion object {
        /** Lighter winds barely change consumption, so they are not mentioned. */
        const val WIND_WORTH_MENTIONING_KMH = 8.0

        /** Rain within this distance of either end is described as "at the start" / "near the destination". */
        const val RAIN_NEAR_END_KM = 15.0
    }
}
