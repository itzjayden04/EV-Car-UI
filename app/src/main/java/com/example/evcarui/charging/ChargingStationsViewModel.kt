package com.example.evcarui.charging

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.evcarui.settings.ChargingConnector
import com.example.evcarui.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the Charging Stations screen shows. */
sealed interface StationsUiState {
    data object Loading : StationsUiState
    data object Error : StationsUiState
    data class Loaded(
        val stations: List<StationSummary>,
        val location: UserLocation,
        val filter: StationFilter
    ) : StationsUiState
}

/**
 * Holds the Charging Stations screen state so it survives screen rotation:
 * filters, map/list choice and the user's location.
 */
class ChargingStationsViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = SettingsRepository(application)

    // The preferred connector from Settings is the starting filter
    private val _filter = MutableStateFlow(StationFilter(connectors = setOf(settings.preferredConnector)))
    val filter: StateFlow<StationFilter> = _filter.asStateFlow()

    private val _location = MutableStateFlow<UserLocation?>(null)
    val location: StateFlow<UserLocation?> = _location.asStateFlow()

    private val _showMap = MutableStateFlow(false)
    val showMap: StateFlow<Boolean> = _showMap.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** Ticks every minute so finished sessions and "free at" times stay current. */
    private val clock = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(CLOCK_TICK_MILLIS)
        }
    }

    val uiState: StateFlow<StationsUiState> = combine(
        ChargingRepository.observeStations(application),
        _filter,
        _location.filterNotNull(),
        clock
    ) { stations, filter, location, now ->
        StationsUiState.Loaded(
            stations = StationSummaries.build(
                stations, location.position, filter, now, ChargingFormat.minuteOfDay(now)
            ),
            location = location,
            filter = filter
        ) as StationsUiState
    }
        .flowOn(Dispatchers.Default)
        .catch { emit(StationsUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StationsUiState.Loading)

    init {
        viewModelScope.launch {
            runCatching { ChargingRepository.refreshIfStale(application) }
        }
        loadLocation()
    }

    /** Gets (or re-gets, e.g. after permission is granted) the user's position. */
    fun loadLocation() {
        viewModelScope.launch {
            _location.value = LocationProvider.currentLocation(getApplication())
        }
    }

    /** Simulates fresh availability. Returns false if it failed. */
    fun refresh(onDone: (Boolean) -> Unit) {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            val ok = runCatching { ChargingRepository.refreshAvailability(getApplication()) }.isSuccess
            _refreshing.value = false
            onDone(ok)
        }
    }

    fun setShowMap(show: Boolean) {
        _showMap.value = show
    }

    fun setAvailableNowOnly(enabled: Boolean) = _filter.update { it.copy(availableNowOnly = enabled) }

    fun setConnectors(connectors: Set<ChargingConnector>) = _filter.update { it.copy(connectors = connectors) }

    fun setLevels(levels: Set<ChargingLevel>) = _filter.update { it.copy(levels = levels) }

    fun setMinPower(kw: Double) = _filter.update { it.copy(minPowerKw = kw) }

    fun clearFilters() {
        _filter.value = StationFilter()
    }

    companion object {
        private const val CLOCK_TICK_MILLIS = 60_000L

        /** Choices offered by the Power filter, in kW (0 = any). */
        val POWER_OPTIONS = listOf(0.0, 7.0, 22.0, 50.0, 150.0)
    }
}
