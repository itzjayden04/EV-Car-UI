package com.example.evcarui.route

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.evcarui.R
import com.example.evcarui.applySystemBarInsetsAsPadding
import com.example.evcarui.charging.ChargingFormat
import com.example.evcarui.charging.GeoMath
import com.example.evcarui.settings.SettingsRepository
import com.example.evcarui.settings.UnitFormatter
import com.example.evcarui.vehicle.VehicleCatalog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * Route planner input: start, destination, departure time, vehicle, battery, reserve,
 * pit stops and what to optimise for. Opened with a [RouteRequest] in the intent
 * ("Edit in planner" on a saved route), the form starts from that request.
 */
class RoutePlannerActivity : AppCompatActivity() {

    private val viewModel: RoutePlannerViewModel by viewModels()
    private var placeDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_route_planner)
        findViewById<View>(R.id.routePlannerMain).applySystemBarInsetsAsPadding()
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<View>(R.id.rowFrom).setOnClickListener { showPlacePicker(forStart = true) }
        findViewById<View>(R.id.rowTo).setOnClickListener { showPlacePicker(forStart = false) }
        findViewById<View>(R.id.btnSwap).setOnClickListener { viewModel.swap() }
        findViewById<View>(R.id.rowVehicle).setOnClickListener { showVehiclePicker() }
        findViewById<Slider>(R.id.sliderBattery).addOnChangeListener { _, value, fromUser ->
            if (fromUser) viewModel.setBattery(value.toInt())
        }
        findViewById<MaterialButton>(R.id.btnPlanRoute).setOnClickListener { planRoute() }
        findViewById<View>(R.id.rowDeparture).setOnClickListener { showDeparturePicker() }
        findViewById<MaterialButton>(R.id.btnSavedRoutes).setOnClickListener {
            startActivity(Intent(this, SavedRoutesActivity::class.java))
        }
        setUpChips()
        RouteRequest.from(intent)?.let { viewModel.prefill(it) }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                SavedRouteRepository.observeCount(this@RoutePlannerActivity).collect { count ->
                    findViewById<MaterialButton>(R.id.btnSavedRoutes).text =
                        if (count == 0) getString(R.string.saved_routes_button)
                        else getString(R.string.saved_routes_button_count, count)
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.form.collect { render(it) }
            }
        }
    }

    override fun onDestroy() {
        placeDialog?.dismiss()
        super.onDestroy()
    }

    private fun setUpChips() {
        val reserve = findViewById<ChipGroup>(R.id.chipGroupReserve)
        listOf(10, 15, 20).forEach { percent ->
            reserve.addView(choiceChip(reserve, getString(R.string.route_percent_chip, percent)).apply {
                tag = percent
                setOnClickListener { viewModel.setReserve(percent) }
            })
        }
        val pitStops = findViewById<ChipGroup>(R.id.chipGroupPitStops)
        listOf(
            PitStopType.FOOD to R.string.route_pit_food,
            PitStopType.HOTEL to R.string.route_pit_hotel,
            PitStopType.RESTROOM to R.string.route_pit_restroom
        ).forEach { (type, label) ->
            pitStops.addView(choiceChip(pitStops, getString(label)).apply {
                tag = type
                setOnClickListener { viewModel.setPitStop(type, isChecked) }
            })
        }
        setUpOptimiseChips()
    }

    private val optimiseLabels = listOf(
        OptimiseFor.FASTEST to R.string.route_optimise_fastest,
        OptimiseFor.FEWEST_STOPS to R.string.route_optimise_fewest,
        OptimiseFor.CHEAPEST to R.string.route_optimise_cheapest
    )

    private fun setUpOptimiseChips() {
        val group = findViewById<ChipGroup>(R.id.chipGroupOptimise)
        optimiseLabels.forEach { (mode, label) ->
            group.addView(choiceChip(group, getString(label)).apply {
                tag = mode
                setOnClickListener { viewModel.setOptimiseFor(mode) }
            })
        }
    }

    private fun choiceChip(group: ChipGroup, text: String) =
        (layoutInflater.inflate(R.layout.item_connector_chip, group, false) as Chip).apply {
            this.text = text
            isCheckable = true
        }

    private fun render(form: RouteForm) {
        findViewById<TextView>(R.id.tvFrom).text = form.from?.name ?: getString(R.string.route_current_location)
        findViewById<TextView>(R.id.tvTo).apply {
            text = form.to?.name ?: getString(R.string.route_choose_destination)
            alpha = if (form.to == null) 0.6f else 1f
        }
        findViewById<View>(R.id.btnSwap).isEnabled = form.from != null && form.to != null
        findViewById<View>(R.id.btnSwap).alpha = if (form.from != null && form.to != null) 1f else 0.3f

        val unit = SettingsRepository(this).distanceUnit
        val vehicle = VehicleCatalog.byId(form.vehicleId)
        findViewById<TextView>(R.id.tvVehicle).text = vehicle.displayName
        findViewById<TextView>(R.id.tvVehicleDetail).text = getString(
            R.string.route_vehicle_detail,
            ChargingFormat.power(vehicle.batteryKwh),
            UnitFormatter.formatDistance(vehicle.fullRangeKm, unit),
            ChargingFormat.power(vehicle.maxDcKw)
        )

        findViewById<TextView>(R.id.tvBattery).text = getString(R.string.route_battery_now, form.batteryPercent)
        findViewById<TextView>(R.id.tvBatteryHint).visibility =
            if (form.vehicleId == VehicleCatalog.default.id) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.tvBatteryHint).setText(R.string.route_battery_from_dashboard)
        findViewById<Slider>(R.id.sliderBattery).value = form.batteryPercent.toFloat()
        val rangeKm = max(0.0, (form.batteryPercent - form.reservePercent) / vehicle.percentPerKm)
        findViewById<TextView>(R.id.tvRange).text =
            getString(R.string.route_range_now, UnitFormatter.formatDistance(rangeKm, unit))

        val reserve = findViewById<ChipGroup>(R.id.chipGroupReserve)
        for (i in 0 until reserve.childCount) {
            val chip = reserve.getChildAt(i) as Chip
            chip.isChecked = chip.tag == form.reservePercent
        }
        val pitStops = findViewById<ChipGroup>(R.id.chipGroupPitStops)
        for (i in 0 until pitStops.childCount) {
            val chip = pitStops.getChildAt(i) as Chip
            chip.isChecked = chip.tag in form.pitStops
        }
        val optimise = findViewById<ChipGroup>(R.id.chipGroupOptimise)
        for (i in 0 until optimise.childCount) {
            val chip = optimise.getChildAt(i) as Chip
            chip.isChecked = chip.tag == form.optimiseFor
        }
        findViewById<TextView>(R.id.tvOptimiseHint).setText(
            when (form.optimiseFor) {
                OptimiseFor.FASTEST -> R.string.route_optimise_fastest_hint
                OptimiseFor.FEWEST_STOPS -> R.string.route_optimise_fewest_hint
                OptimiseFor.CHEAPEST -> R.string.route_optimise_cheapest_hint
            }
        )
        findViewById<TextView>(R.id.tvDeparture).text = departureLabel(this, form.departureMillis)
        findViewById<MaterialButton>(R.id.btnPlanRoute).isEnabled = form.to != null
    }

    // ---------------------------------------------------------------------
    // Departure time
    // ---------------------------------------------------------------------

    /** Now, or a time today, tomorrow or the day after (the weather forecast covers these). */
    private fun showDeparturePicker() {
        val days = (0..2).map { offset -> Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) } }
        val labels = listOf(
            getString(R.string.route_departure_now),
            getString(R.string.route_day_today),
            getString(R.string.route_day_tomorrow),
            dayLabel(this, days[2].timeInMillis)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.route_departure_title)
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == 0) viewModel.setDeparture(null) else pickTime(days[which - 1])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun pickTime(day: Calendar) {
        val current = viewModel.form.value.departureMillis?.let { Calendar.getInstance().apply { timeInMillis = it } }
            ?: Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(if (DateFormat.is24HourFormat(this)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
            .setHour(current.get(Calendar.HOUR_OF_DAY))
            .setMinute(current.get(Calendar.MINUTE))
            .setTitleText(R.string.route_departure_pick_time)
            .build()
        picker.addOnPositiveButtonClickListener {
            val chosen = (day.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, picker.hour)
                set(Calendar.MINUTE, picker.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            // A time earlier today has passed: the user almost certainly means tomorrow
            if (chosen.timeInMillis < System.currentTimeMillis()) {
                chosen.add(Calendar.DAY_OF_YEAR, 1)
                Snackbar.make(
                    findViewById(R.id.routePlannerMain),
                    getString(R.string.route_departure_passed, ChargingFormat.time(this, chosen.timeInMillis)),
                    Snackbar.LENGTH_LONG
                ).show()
            }
            viewModel.setDeparture(chosen.timeInMillis)
        }
        picker.show(supportFragmentManager, "departure_time")
    }

    private fun planRoute() {
        val form = viewModel.form.value
        val request = form.toRequest() ?: return
        val from = request.from
        if (from != null && GeoMath.distanceKm(from.position, request.to.position) < 0.2) {
            Toast.makeText(this, R.string.route_same_place, Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(request.putInto(Intent(this, RouteResultActivity::class.java)))
    }

    private fun showVehiclePicker() {
        val vehicles = VehicleCatalog.all
        val current = vehicles.indexOfFirst { it.id == viewModel.form.value.vehicleId }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.route_choose_vehicle)
            .setSingleChoiceItems(vehicles.map { it.displayName }.toTypedArray(), current) { dialog, which ->
                viewModel.setVehicle(vehicles[which].id)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ---------------------------------------------------------------------
    // Place picker
    // ---------------------------------------------------------------------

    private fun showPlacePicker(forStart: Boolean) {
        viewModel.resetSearch()
        val view = layoutInflater.inflate(R.layout.dialog_place_search, null)
        val input = view.findViewById<TextInputEditText>(R.id.etPlaceSearch)
        val status = view.findViewById<TextView>(R.id.tvPlaceStatus)
        val progress = view.findViewById<ProgressBar>(R.id.pbPlaceSearch)
        val currentLocation = Place(
            getString(R.string.route_current_location), getString(R.string.place_current_location_detail), 0.0, 0.0
        )

        lateinit var dialog: AlertDialog
        val adapter = PlaceAdapter { place ->
            if (forStart) viewModel.setFrom(if (place === currentLocation) null else place)
            else viewModel.setTo(place)
            dialog.dismiss()
        }
        view.findViewById<RecyclerView>(R.id.rvPlaces).apply {
            layoutManager = LinearLayoutManager(this@RoutePlannerActivity)
            this.adapter = adapter
        }

        fun search() {
            val query = input.text?.toString().orEmpty().trim()
            if (query.length < 3) {
                status.setText(R.string.place_search_short)
                return
            }
            viewModel.searchOnline(query)
        }
        input.doAfterTextChanged { viewModel.filterPopular(it?.toString().orEmpty()) }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) { search(); true } else false
        }
        view.findViewById<TextInputLayout>(R.id.tilPlaceSearch).setEndIconOnClickListener { search() }

        val job = lifecycleScope.launch {
            viewModel.search.collect { state ->
                progress.visibility = if (state.loading) View.VISIBLE else View.GONE
                status.text = when {
                    state.loading -> getString(R.string.place_searching)
                    state.offline -> getString(R.string.place_offline)
                    !state.showingPopular && state.results.isEmpty() -> getString(R.string.place_no_results)
                    state.showingPopular -> getString(R.string.place_popular)
                    else -> getString(R.string.place_results)
                }
                // "Current location" is offered for the start only, above the built-in places
                adapter.submitList(
                    if (forStart && state.showingPopular && input.text.isNullOrBlank()) listOf(currentLocation) + state.results
                    else state.results
                )
            }
        }

        dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (forStart) R.string.route_from else R.string.route_to)
            .setView(view)
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { job.cancel(); placeDialog = null }
            .show()
        placeDialog = dialog
    }

    companion object {
        /** Opens the planner filled in from [request] (e.g. a saved route). */
        fun intent(context: Context, request: RouteRequest): Intent =
            request.putInto(Intent(context, RoutePlannerActivity::class.java))

        /** "Now", "Today, 7:30 AM", "Tomorrow, 7:30 AM" or "Thu 10 Dec, 7:30 AM". */
        fun departureLabel(context: Context, millis: Long?): String {
            if (millis == null) return context.getString(R.string.route_departure_now)
            val time = ChargingFormat.time(context, millis)
            val days = java.time.temporal.ChronoUnit.DAYS.between(
                java.time.LocalDate.now(),
                java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            )
            return when (days) {
                0L -> context.getString(R.string.route_departure_today, time)
                1L -> context.getString(R.string.route_departure_tomorrow, time)
                else -> context.getString(R.string.route_departure_day, dayLabel(context, millis), time)
            }
        }

        private fun dayLabel(context: Context, millis: Long): String {
            val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM")
            return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
        }
    }
}
