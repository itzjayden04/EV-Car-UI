package com.example.evcarui.route

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.evcarui.R
import com.example.evcarui.charging.ChargingFormat
import com.example.evcarui.data.SavedRouteEntity
import com.example.evcarui.settings.DistanceUnit
import com.example.evcarui.settings.UnitFormatter
import com.example.evcarui.vehicle.VehicleCatalog

/** Rows of Saved Routes: tap to plan again, ⋮ for rename, edit and delete. */
class SavedRouteAdapter(
    private val unit: () -> DistanceUnit,
    private val onClick: (SavedRouteEntity) -> Unit,
    private val onMore: (SavedRouteEntity, View) -> Unit
) : ListAdapter<SavedRouteEntity, SavedRouteAdapter.ViewHolder>(DIFF) {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.tvSavedName)
        val places: TextView = view.findViewById(R.id.tvSavedPlaces)
        val vehicle: TextView = view.findViewById(R.id.tvSavedVehicle)
        val summary: TextView = view.findViewById(R.id.tvSavedSummary)
        val whenText: TextView = view.findViewById(R.id.tvSavedWhen)
        val more: TextView = view.findViewById(R.id.btnSavedMore)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_saved_route, parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val route = getItem(position)
        val context = holder.itemView.context
        val request = SavedRouteRepository.toRequest(route)

        holder.name.text = route.name
        holder.places.text = context.getString(
            R.string.saved_route_places,
            if (route.fromCurrentLocation) context.getString(R.string.route_current_location) else route.fromName,
            route.toName
        )
        holder.vehicle.text = context.getString(
            R.string.saved_route_vehicle,
            VehicleCatalog.byId(route.vehicleId).displayName,
            route.batteryPercent,
            context.getString(
                when (request.optimiseFor) {
                    OptimiseFor.FASTEST -> R.string.route_optimise_fastest
                    OptimiseFor.FEWEST_STOPS -> R.string.route_optimise_fewest
                    OptimiseFor.CHEAPEST -> R.string.route_optimise_cheapest
                }
            )
        )
        holder.summary.text = route.totalMinutes?.let { minutes ->
            context.getString(
                R.string.saved_route_summary,
                UnitFormatter.formatDistance(route.distanceKm, unit()),
                ChargingFormat.duration(context, minutes),
                if (route.stopCount == 0) context.getString(R.string.saved_route_no_charging)
                else context.resources.getQuantityString(R.plurals.saved_route_stops, route.stopCount, route.stopCount),
                ChargingFormat.price(route.chargingCostRm)
            )
        } ?: context.getString(R.string.saved_route_incomplete)
        holder.whenText.text = context.getString(
            R.string.saved_route_last_planned, ChargingFormat.dateTime(context, route.lastUsedAt)
        )
        holder.itemView.setOnClickListener { onClick(route) }
        holder.more.contentDescription = context.getString(R.string.saved_route_more, route.name)
        holder.more.setOnClickListener { onMore(route, it) }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<SavedRouteEntity>() {
            override fun areItemsTheSame(a: SavedRouteEntity, b: SavedRouteEntity) = a.id == b.id
            override fun areContentsTheSame(a: SavedRouteEntity, b: SavedRouteEntity) = a == b
        }
    }
}
