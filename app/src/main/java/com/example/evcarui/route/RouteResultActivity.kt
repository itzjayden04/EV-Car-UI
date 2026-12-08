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
import kotlinx.coroutines.launch
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline as MapPolyline
import java.util.Locale
import kotlin.math.floor

/** The planned trip: route on a map, summary, charging stops with pit stops, and navigation. */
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
                viewModel.state.collect { render(it) }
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
            renderJourney(state)
            renderMap(state)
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

    private fun point(icon: String, title: String, detail: String): View {
        val view = layoutInflater.inflate(R.layout.item_route_point, findViewById(R.id.containerJourney), false)
        view.findViewById<TextView>(R.id.tvPointIcon).text = icon
        view.findViewById<TextView>(R.id.tvPointTitle).text = title
        view.findViewById<TextView>(R.id.tvPointDetail).text = detail
        return view
    }

    private fun stopView(state: RouteResultState.Ready, index: Int, stop: RouteStop): View {
        val view = layoutInflater.inflate(R.layout.item_route_stop, findViewById(R.id.containerJourney), false)
        view.findViewById<TextView>(R.id.tvStopNumber).text = (index + 1).toString()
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
}
