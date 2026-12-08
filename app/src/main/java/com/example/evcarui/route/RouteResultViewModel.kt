package com.example.evcarui.route

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.evcarui.charging.LocationProvider
import com.example.evcarui.charging.LocationSource
import com.example.evcarui.data.SavedRouteEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface RouteResultState {
    data object Loading : RouteResultState
    data object Error : RouteResultState
    data class Ready(
        val request: RouteRequest,
        val start: Place,
        val plan: RoutePlan,
        /** The trip starts at the demo location because GPS was unavailable. */
        val usedFallbackLocation: Boolean,
        val departureMillis: Long
    ) : RouteResultState
}

/** Plans the route once and keeps the result across screen rotation; saves it on request. */
@OptIn(ExperimentalCoroutinesApi::class)
class RouteResultViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow<RouteResultState>(RouteResultState.Loading)
    val state: StateFlow<RouteResultState> = _state.asStateFlow()
    private var request: RouteRequest? = null

    private val savedRouteId = MutableStateFlow<Long?>(null)

    /** The saved route this result belongs to, if saved (null again if it is deleted elsewhere). */
    val savedRoute: StateFlow<SavedRouteEntity?> = savedRouteId
        .flatMapLatest { id -> if (id == null) flowOf(null) else SavedRouteRepository.observe(application, id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saved = Channel<Unit>(Channel.CONFLATED)

    /** Fires once each time the user saves this route. */
    val saved: Flow<Unit> = _saved.receiveAsFlow()

    fun load(request: RouteRequest, force: Boolean = false) {
        if (this.request == request && !force) return
        this.request = request
        if (savedRouteId.value == null) savedRouteId.value = request.savedRouteId
        _state.value = RouteResultState.Loading
        viewModelScope.launch {
            _state.value = try {
                val app = getApplication<Application>()
                var fallback = false
                val start = request.from ?: LocationProvider.currentLocation(app).let { location ->
                    fallback = location.source != LocationSource.DEVICE
                    Place(
                        app.getString(com.example.evcarui.R.string.route_current_location), "",
                        location.position.latitude, location.position.longitude
                    )
                }
                // "Now" is fixed when planning, so the times shown match the estimate
                val departure = request.departureMillis ?: System.currentTimeMillis()
                val plan = RouteRepository.plan(
                    app, start.position, request.to.position, request.vehicle, request.options(), departure
                )
                SavedRouteRepository.log(app, "Route planned", "${start.name} → ${request.to.name}")
                request.savedRouteId?.let { SavedRouteRepository.recordPlanned(app, it, plan) }
                RouteResultState.Ready(request, start, plan, fallback, departure)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                RouteResultState.Error
            }
        }
    }

    fun retry() {
        request?.let { load(it, force = true) }
    }

    fun save(name: String) {
        val ready = _state.value as? RouteResultState.Ready ?: return
        if (savedRouteId.value != null || name.isBlank()) return
        viewModelScope.launch {
            savedRouteId.value = SavedRouteRepository.save(getApplication(), name, ready.request, ready.start, ready.plan)
            _saved.trySend(Unit)
        }
    }
}
