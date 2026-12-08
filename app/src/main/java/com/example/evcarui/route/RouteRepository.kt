package com.example.evcarui.route

import android.content.Context
import com.example.evcarui.charging.ChargingRepository
import com.example.evcarui.charging.LatLng
import com.example.evcarui.vehicle.VehicleModel
import kotlinx.coroutines.flow.first

/** Gets a road route (online, or the offline estimate) and plans the charging stops. */
object RouteRepository {

    /** The online route, or the offline estimate if the routing service cannot be reached. */
    suspend fun route(
        from: LatLng,
        to: LatLng,
        online: suspend (LatLng, LatLng) -> RouteGeometry = OnlineServices::route
    ): RouteGeometry = try {
        online(from, to)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        HighwayNetwork.route(from, to)
    }

    suspend fun plan(
        context: Context,
        from: LatLng,
        to: LatLng,
        vehicle: VehicleModel,
        options: PlanOptions
    ): RoutePlan {
        val geometry = route(from, to)
        // Fresh availability, so stops avoid chargers that are out of service right now
        ChargingRepository.refreshIfStale(context)
        val stations = ChargingRepository.observeStations(context).first()
        return RoutePlanner.plan(geometry, vehicle, options, stations)
    }
}
