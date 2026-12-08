package com.example.evcarui.charging

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.evcarui.R
import com.example.evcarui.applySystemBarInsetsAsPadding
import com.example.evcarui.settings.ChargingConnector
import com.example.evcarui.settings.SettingsRepository
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration as OsmConfiguration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File

/**
 * Finds charging stations: a list or OpenStreetMap view of demo stations,
 * sorted by distance, with connector / level / power / availability filters.
 */
class ChargingStationsActivity : AppCompatActivity() {

    private val viewModel: ChargingStationsViewModel by viewModels()

    private lateinit var adapter: ChargingStationAdapter
    private lateinit var rvStations: RecyclerView
    private lateinit var mapView: MapView
    private lateinit var tvEmpty: TextView
    private lateinit var progress: ProgressBar
    private lateinit var tvResultCount: TextView
    private lateinit var tvLocationStatus: TextView
    private lateinit var btnEnableLocation: MaterialButton
    private lateinit var btnRefresh: ImageButton
    private lateinit var chipAvailableNow: Chip
    private lateinit var chipConnector: Chip
    private lateinit var chipLevel: Chip
    private lateinit var chipPower: Chip
    private lateinit var chipClearFilters: Chip

    /** True after the user chose "Don't ask again"; the button then opens system settings. */
    private var locationPermanentlyDenied = false

    /** Centre the map on the user only once, so it does not jump on every refresh. */
    private var mapCentred = false

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val granted = result.values.any { it }
            if (!granted) {
                locationPermanentlyDenied =
                    !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            viewModel.loadLocation()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureOsmdroid()
        setContentView(R.layout.activity_charging_stations)
        findViewById<View>(R.id.chargingMain).applySystemBarInsetsAsPadding()

        bindViews()
        setUpList()
        setUpMap()
        setUpViewToggle()
        setUpFilters()

        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        btnRefresh.setOnClickListener { refresh() }
        btnEnableLocation.setOnClickListener { requestLocationAccess() }

        // Ask once when the screen is first opened (not again after rotation)
        if (savedInstanceState == null && !LocationProvider.hasPermission(this)) {
            requestLocationPermission()
        }

        observeState()
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
        // Returning from system settings with permission now granted
        if (LocationProvider.hasPermission(this) &&
            viewModel.location.value?.source == LocationSource.DEMO_NO_PERMISSION
        ) {
            viewModel.loadLocation()
        }
    }

    override fun onPause() {
        mapView.onPause()
        super.onPause()
    }

    // ---------------------------------------------------------------------
    // Setup
    // ---------------------------------------------------------------------

    private fun bindViews() {
        rvStations = findViewById(R.id.rvStations)
        mapView = findViewById(R.id.mapView)
        tvEmpty = findViewById(R.id.tvEmptyStations)
        progress = findViewById(R.id.progressStations)
        tvResultCount = findViewById(R.id.tvResultCount)
        tvLocationStatus = findViewById(R.id.tvLocationStatus)
        btnEnableLocation = findViewById(R.id.btnEnableLocation)
        btnRefresh = findViewById(R.id.btnRefresh)
        chipAvailableNow = findViewById(R.id.chipAvailableNow)
        chipConnector = findViewById(R.id.chipConnector)
        chipLevel = findViewById(R.id.chipLevel)
        chipPower = findViewById(R.id.chipPower)
        chipClearFilters = findViewById(R.id.chipClearFilters)
    }

    /** osmdroid must know where to cache tiles and how to identify itself to OpenStreetMap. */
    private fun configureOsmdroid() {
        OsmConfiguration.getInstance().apply {
            load(applicationContext, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }
    }

    private fun setUpList() {
        adapter = ChargingStationAdapter(SettingsRepository(this).distanceUnit) { openDetails(it) }
        rvStations.layoutManager = LinearLayoutManager(this)
        rvStations.adapter = adapter
    }

    private fun setUpMap() {
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
        mapView.controller.setZoom(12.0)
        mapView.controller.setCenter(GeoPoint(DemoStations.DEMO_LATITUDE, DemoStations.DEMO_LONGITUDE))

        // Darker map tiles in dark mode
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        if (night) mapView.overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
    }

    private fun setUpViewToggle() {
        val toggle = findViewById<MaterialButtonToggleGroup>(R.id.toggleView)
        toggle.check(if (viewModel.showMap.value) R.id.btnViewMap else R.id.btnViewList)
        toggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) viewModel.setShowMap(checkedId == R.id.btnViewMap)
        }
    }

    private fun setUpFilters() {
        chipAvailableNow.setOnClickListener {
            viewModel.setAvailableNowOnly(chipAvailableNow.isChecked)
        }
        chipConnector.setOnClickListener { showConnectorDialog() }
        chipConnector.setOnCloseIconClickListener { showConnectorDialog() }
        chipLevel.setOnClickListener { showLevelDialog() }
        chipLevel.setOnCloseIconClickListener { showLevelDialog() }
        chipPower.setOnClickListener { showPowerDialog() }
        chipPower.setOnCloseIconClickListener { showPowerDialog() }
        chipClearFilters.setOnClickListener { viewModel.clearFilters() }
    }

    // ---------------------------------------------------------------------
    // State
    // ---------------------------------------------------------------------

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect(::render) }
                launch { viewModel.filter.collect(::renderFilterChips) }
                launch { viewModel.location.collect(::renderLocation) }
                launch { viewModel.refreshing.collect { btnRefresh.isEnabled = !it } }
                launch {
                    viewModel.showMap.collect { showMap ->
                        mapView.visibility = if (showMap) View.VISIBLE else View.GONE
                        rvStations.visibility = if (showMap) View.GONE else View.VISIBLE
                    }
                }
            }
        }
    }

    private fun render(state: StationsUiState) {
        when (state) {
            StationsUiState.Loading -> {
                progress.visibility = View.VISIBLE
                tvEmpty.visibility = View.GONE
            }

            StationsUiState.Error -> {
                progress.visibility = View.GONE
                tvEmpty.visibility = View.VISIBLE
                tvEmpty.setText(R.string.charging_load_failed)
                adapter.submitList(emptyList())
            }

            is StationsUiState.Loaded -> {
                progress.visibility = View.GONE
                adapter.submitList(state.stations)
                updateMarkers(state.stations, state.location)
                tvResultCount.text = resources.getQuantityString(
                    R.plurals.charging_result_count, state.stations.size, state.stations.size
                )
                tvEmpty.setText(R.string.charging_no_results)
                tvEmpty.visibility = if (state.stations.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun renderLocation(location: UserLocation?) {
        tvLocationStatus.setText(
            when (location?.source) {
                null -> R.string.charging_locating
                LocationSource.DEVICE -> R.string.charging_location_device
                LocationSource.DEMO_NO_PERMISSION -> R.string.charging_location_no_permission
                LocationSource.DEMO_UNAVAILABLE -> R.string.charging_location_unavailable
                LocationSource.DEMO_TOO_FAR -> R.string.charging_location_too_far
            }
        )
        btnEnableLocation.visibility =
            if (location?.source == LocationSource.DEMO_NO_PERMISSION) View.VISIBLE else View.GONE
    }

    private fun renderFilterChips(filter: StationFilter) {
        chipAvailableNow.isChecked = filter.availableNowOnly

        chipConnector.isChecked = filter.connectors.isNotEmpty()
        chipConnector.text = if (filter.connectors.isEmpty()) getString(R.string.filter_connector)
        else filter.connectors.sorted().joinToString(", ") { it.displayName }

        chipLevel.isChecked = filter.levels.isNotEmpty()
        chipLevel.text = if (filter.levels.isEmpty()) getString(R.string.filter_level)
        else filter.levels.sorted().joinToString(", ") { it.displayName }

        chipPower.isChecked = filter.minPowerKw > 0
        chipPower.text = if (filter.minPowerKw > 0)
            getString(R.string.filter_power_at_least, ChargingFormat.power(filter.minPowerKw))
        else getString(R.string.filter_power)

        chipClearFilters.visibility = if (filter.isDefault) View.GONE else View.VISIBLE
    }

    // ---------------------------------------------------------------------
    // Map
    // ---------------------------------------------------------------------

    private fun updateMarkers(stations: List<StationSummary>, location: UserLocation) {
        mapView.overlays.clear()

        for (summary in stations) {
            Marker(mapView).apply {
                position = GeoPoint(summary.station.latitude, summary.station.longitude)
                icon = ContextCompat.getDrawable(
                    this@ChargingStationsActivity, ChargingFormat.markerFor(summary.availability)
                )
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = summary.station.name
                setOnMarkerClickListener { _, _ ->
                    openDetails(summary)
                    true
                }
                mapView.overlays.add(this)
            }
        }

        // "You are here" (or the demo location), added last so it is drawn on top
        Marker(mapView).apply {
            position = GeoPoint(location.position.latitude, location.position.longitude)
            icon = ContextCompat.getDrawable(this@ChargingStationsActivity, R.drawable.bg_user_location)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
            mapView.overlays.add(this)
        }

        if (!mapCentred) {
            mapView.controller.setCenter(GeoPoint(location.position.latitude, location.position.longitude))
            mapCentred = true
        }
        mapView.invalidate()
    }

    // ---------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------

    private fun openDetails(summary: StationSummary) {
        val location = viewModel.location.value?.position ?: LocationProvider.demoLocation
        startActivity(
            StationDetailsActivity.intent(this, summary.station.id, location)
        )
    }

    private fun refresh() {
        viewModel.refresh { ok ->
            Toast.makeText(
                this,
                if (ok) R.string.charging_refreshed else R.string.charging_load_failed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun requestLocationPermission() {
        locationPermissionLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    private fun requestLocationAccess() {
        if (!locationPermanentlyDenied) {
            requestLocationPermission()
            return
        }
        // Android will not show the permission dialog again; send the user to app settings
        Toast.makeText(this, R.string.charging_location_settings_hint, Toast.LENGTH_LONG).show()
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        )
    }

    private fun showConnectorDialog() {
        renderFilterChips(viewModel.filter.value) // undo the chip's own toggle
        val options = ChargingConnector.entries
        val checked = BooleanArray(options.size) { options[it] in viewModel.filter.value.connectors }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.filter_connector_title)
            .setMultiChoiceItems(options.map { it.displayName }.toTypedArray(), checked) { _, i, isChecked ->
                checked[i] = isChecked
            }
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.filter_any) { _, _ -> viewModel.setConnectors(emptySet()) }
            .setPositiveButton(R.string.filter_apply) { _, _ ->
                viewModel.setConnectors(options.filterIndexed { i, _ -> checked[i] }.toSet())
            }
            .show()
    }

    private fun showLevelDialog() {
        renderFilterChips(viewModel.filter.value)
        val options = ChargingLevel.entries
        val checked = BooleanArray(options.size) { options[it] in viewModel.filter.value.levels }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.filter_level_title)
            .setMultiChoiceItems(options.map { it.displayName }.toTypedArray(), checked) { _, i, isChecked ->
                checked[i] = isChecked
            }
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.filter_any) { _, _ -> viewModel.setLevels(emptySet()) }
            .setPositiveButton(R.string.filter_apply) { _, _ ->
                viewModel.setLevels(options.filterIndexed { i, _ -> checked[i] }.toSet())
            }
            .show()
    }

    private fun showPowerDialog() {
        renderFilterChips(viewModel.filter.value)
        val options = ChargingStationsViewModel.POWER_OPTIONS
        val labels = options.map { kw ->
            if (kw == 0.0) getString(R.string.filter_power_any)
            else getString(R.string.filter_power_at_least, ChargingFormat.power(kw))
        }.toTypedArray()
        val selected = options.indexOf(viewModel.filter.value.minPowerKw).coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.filter_power_title)
            .setSingleChoiceItems(labels, selected) { dialog, i ->
                viewModel.setMinPower(options[i])
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
