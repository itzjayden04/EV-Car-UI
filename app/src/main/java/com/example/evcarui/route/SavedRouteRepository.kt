package com.example.evcarui.route

import android.content.Context
import com.example.evcarui.ActivityLogRepository
import com.example.evcarui.data.EVCarDatabase
import com.example.evcarui.data.SavedRouteDao
import com.example.evcarui.data.SavedRouteEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

/** Saved routes in Room, with an Activity Log entry for each change the user makes. */
object SavedRouteRepository {

    private const val LOG_ICON = "🗺️"

    fun observeAll(context: Context): Flow<List<SavedRouteEntity>> = dao(context).observeAll()

    fun observeCount(context: Context): Flow<Int> = dao(context).observeCount()

    fun observe(context: Context, id: Long): Flow<SavedRouteEntity?> = dao(context).observe(id)

    /** Saves the request and its plan; [start] is where the plan actually started. */
    suspend fun save(
        context: Context,
        name: String,
        request: RouteRequest,
        start: Place,
        plan: RoutePlan,
        now: Long = System.currentTimeMillis()
    ): Long {
        val id = dao(context).insert(toEntity(name.trim(), request, start, plan, now))
        log(context, "Route saved", name.trim())
        return id
    }

    /** Refreshes the list's numbers after a saved route is planned again. */
    suspend fun recordPlanned(context: Context, id: Long, plan: RoutePlan, now: Long = System.currentTimeMillis()) {
        val route = dao(context).get(id) ?: return
        dao(context).update(route.withPlan(plan).copy(lastUsedAt = now))
    }

    suspend fun rename(context: Context, route: SavedRouteEntity, name: String) {
        dao(context).update(route.copy(name = name.trim()))
        log(context, "Route renamed", name.trim())
    }

    suspend fun delete(context: Context, route: SavedRouteEntity) {
        dao(context).delete(route)
        log(context, "Route deleted", route.name)
    }

    /** Undo of [delete]: puts the same row back. */
    suspend fun restore(context: Context, route: SavedRouteEntity) {
        dao(context).insert(route)
        log(context, "Route restored", route.name)
    }

    fun toEntity(name: String, request: RouteRequest, start: Place, plan: RoutePlan, now: Long): SavedRouteEntity {
        val from = request.from ?: start
        return SavedRouteEntity(
            name = name,
            fromCurrentLocation = request.from == null,
            fromName = from.name,
            fromDetail = from.detail,
            fromLatitude = from.latitude,
            fromLongitude = from.longitude,
            toName = request.to.name,
            toDetail = request.to.detail,
            toLatitude = request.to.latitude,
            toLongitude = request.to.longitude,
            vehicleId = request.vehicleId,
            batteryPercent = request.batteryPercent,
            reservePercent = request.reservePercent,
            pitStops = request.pitStops.sortedBy { it.ordinal }.joinToString(",") { it.name },
            optimiseFor = request.optimiseFor.name,
            distanceKm = 0.0,
            totalMinutes = null,
            stopCount = 0,
            chargingCostRm = 0.0,
            createdAt = now,
            lastUsedAt = now
        ).withPlan(plan)
    }

    /** The planner request to replay; "current location" starts are located again. */
    fun toRequest(route: SavedRouteEntity): RouteRequest = RouteRequest(
        from = if (route.fromCurrentLocation) null
        else Place(route.fromName, route.fromDetail, route.fromLatitude, route.fromLongitude),
        to = Place(route.toName, route.toDetail, route.toLatitude, route.toLongitude),
        vehicleId = route.vehicleId,
        batteryPercent = route.batteryPercent,
        reservePercent = route.reservePercent,
        pitStops = route.pitStops.split(",")
            .mapNotNull { name -> PitStopType.entries.firstOrNull { it.name == name } }.toSet(),
        optimiseFor = OptimiseFor.entries.firstOrNull { it.name == route.optimiseFor } ?: OptimiseFor.FASTEST,
        departureMillis = null,
        savedRouteId = route.id
    )

    /** "KL Sentral → George Town", used as the suggested name. */
    fun defaultName(start: Place, request: RouteRequest): String = "${(request.from ?: start).name} → ${request.to.name}"

    private fun SavedRouteEntity.withPlan(plan: RoutePlan) = copy(
        distanceKm = plan.distanceKm,
        totalMinutes = if (plan.problem == null) plan.totalMinutes else null,
        stopCount = plan.stops.size,
        chargingCostRm = plan.chargingCostRm
    )

    internal suspend fun log(context: Context, name: String, status: String) {
        try {
            ActivityLogRepository.addLog(context, LOG_ICON, name, status)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }

    private fun dao(context: Context): SavedRouteDao = EVCarDatabase.getInstance(context).savedRouteDao()
}
