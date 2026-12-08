package com.example.evcarui.route

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.evcarui.vehicle.VehicleCatalog
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The planner form. A null [from] means the user's current location. */
data class RouteForm(
    val from: Place?,
    val to: Place?,
    val vehicleId: String,
    val batteryPercent: Int,
    val reservePercent: Int,
    val pitStops: Set<PitStopType>
) {
    fun toRequest(): RouteRequest? = to?.let {
        RouteRequest(from, it, vehicleId, batteryPercent, reservePercent, pitStops)
    }
}

/** The place-search dialog. */
data class PlaceSearchState(
    val results: List<Place>,
    /** True while showing built-in places rather than search results. */
    val showingPopular: Boolean,
    val loading: Boolean = false,
    val offline: Boolean = false
)

/** Holds the planner form (surviving rotation) and runs place searches. */
class RoutePlannerViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = RoutePreferences(application)

    private val _form = MutableStateFlow(
        RouteForm(
            from = null,
            to = null,
            vehicleId = preferences.vehicleId,
            batteryPercent = preferences.batteryFor(preferences.vehicleId),
            reservePercent = preferences.reservePercent,
            pitStops = preferences.pitStops
        )
    )
    val form: StateFlow<RouteForm> = _form.asStateFlow()

    private val _search = MutableStateFlow(PlaceSearchState(PopularPlaces.all, showingPopular = true))
    val search: StateFlow<PlaceSearchState> = _search.asStateFlow()
    private var searchJob: Job? = null

    fun setFrom(place: Place?) = _form.update { it.copy(from = place) }

    fun setTo(place: Place) = _form.update { it.copy(to = place) }

    /** Swaps start and destination; "current location" can only be a start. */
    fun swap() = _form.update { form ->
        val to = form.to ?: return@update form
        val from = form.from ?: return@update form
        form.copy(from = to, to = from)
    }

    fun setVehicle(vehicleId: String) {
        preferences.vehicleId = vehicleId
        _form.update { it.copy(vehicleId = vehicleId, batteryPercent = preferences.batteryFor(vehicleId)) }
    }

    fun setBattery(percent: Int) {
        if (_form.value.vehicleId != VehicleCatalog.default.id) preferences.otherVehicleBattery = percent
        _form.update { it.copy(batteryPercent = percent) }
    }

    fun setReserve(percent: Int) {
        preferences.reservePercent = percent
        _form.update { it.copy(reservePercent = percent) }
    }

    fun setPitStop(type: PitStopType, wanted: Boolean) {
        _form.update { it.copy(pitStops = if (wanted) it.pitStops + type else it.pitStops - type) }
        preferences.pitStops = _form.value.pitStops
    }

    /** Filters the built-in places while typing (no network). */
    fun filterPopular(query: String) {
        searchJob?.cancel()
        _search.value = PlaceSearchState(PopularPlaces.filter(query), showingPopular = true)
    }

    /** Searches OpenStreetMap when the user taps Search; built-in places if offline. */
    fun searchOnline(query: String) {
        searchJob?.cancel()
        _search.update { it.copy(loading = true, offline = false) }
        searchJob = viewModelScope.launch {
            _search.value = try {
                PlaceSearchState(OnlineServices.searchPlaces(query), showingPopular = false)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                PlaceSearchState(PopularPlaces.filter(query), showingPopular = true, offline = true)
            }
        }
    }

    fun resetSearch() = filterPopular("")
}
