package com.example.evcarui.route

import android.content.Context
import com.example.evcarui.charging.ChargingRepository
import com.example.evcarui.charging.LatLng
import com.example.evcarui.vehicle.VehicleModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlin.math.ceil

/** Gets a road route (online, or the offline estimate), its conditions, and plans the charging stops. */
object RouteRepository {

    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

    /** The online route, or the offline estimate if the routing service cannot be reached. */
    suspend fun route(
        from: LatLng,
        to: LatLng,
        online: suspend (LatLng, LatLng) -> RouteGeometry = OnlineServices::route
    ): RouteGeometry = try {
        online(from, to)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        HighwayNetwork.route(from, to)
    }

    /**
     * Energy and time along the route with elevation, the weather forecast and typical
     * traffic. Elevation and weather each fall back to "typical" on their own if the
     * service cannot be reached; traffic needs no network.
     */
    suspend fun profile(
        geometry: RouteGeometry,
        vehicle: VehicleModel,
        departureMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        elevationService: suspend (List<RouteSample>) -> List<Double> = OnlineServices::elevations,
        weatherService: suspend (List<RouteSample>, Int) -> List<WeatherForecast> = OnlineServices::forecasts
    ): TripProfile = coroutineScope {
        val elevationSamples = RouteSampler.forElevation(geometry)
        val weatherSamples = RouteSampler.forWeather(geometry)
        // Days of forecast from today that cover the departure and a long drive after it
        val days = ceil((departureMillis - nowMillis).coerceAtLeast(0L).toDouble() / DAY_MILLIS).toInt() + 2
        val elevations = async { orNull { elevationService(elevationSamples) } }
        val weather = async { orNull { weatherService(weatherSamples, days) } }
        TripProfileBuilder.build(geometry, vehicle, elevationSamples, elevations.await(), weather.await(), departureMillis)
    }

    suspend fun plan(
        context: Context,
        from: LatLng,
        to: LatLng,
        vehicle: VehicleModel,
        options: PlanOptions,
        departureMillis: Long
    ): RoutePlan {
        val geometry = route(from, to)
        val profile = profile(geometry, vehicle, departureMillis)
        // Fresh availability, so stops avoid chargers that are out of service right now
        ChargingRepository.refreshIfStale(context)
        val stations = ChargingRepository.observeStations(context).first()
        return RoutePlanner.plan(geometry, vehicle, options, stations, profile)
    }

    private suspend fun <T> orNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        null
    }
}
