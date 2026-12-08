package com.example.evcarui.charging

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.evcarui.R
import com.example.evcarui.settings.DistanceUnit

/** Station cards in the Charging Stations list. */
class ChargingStationAdapter(
    private val distanceUnit: DistanceUnit,
    private val onStationClick: (StationSummary) -> Unit
) : ListAdapter<StationSummary, ChargingStationAdapter.StationViewHolder>(DIFF_CALLBACK) {

    class StationViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvName: TextView = itemView.findViewById(R.id.tvStationName)
        val tvDistance: TextView = itemView.findViewById(R.id.tvStationDistance)
        val tvOperator: TextView = itemView.findViewById(R.id.tvStationOperator)
        val viewStatusDot: View = itemView.findViewById(R.id.viewStatusDot)
        val tvAvailability: TextView = itemView.findViewById(R.id.tvStationAvailability)
        val tvWait: TextView = itemView.findViewById(R.id.tvStationWait)
        val tvConnectors: TextView = itemView.findViewById(R.id.tvStationConnectors)
        val tvSpeedPrice: TextView = itemView.findViewById(R.id.tvStationSpeedPrice)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StationViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_charging_station, parent, false)
        return StationViewHolder(view)
    }

    override fun onBindViewHolder(holder: StationViewHolder, position: Int) {
        val summary = getItem(position)
        val context = holder.itemView.context
        val station = summary.station

        holder.tvName.text = station.name
        holder.tvDistance.text = ChargingFormat.distance(summary.distanceKm, distanceUnit)

        val openText = when {
            station.opensAtMinute == null -> context.getString(R.string.station_open_24h)
            summary.isOpenNow -> context.getString(R.string.station_open_now)
            else -> context.getString(R.string.station_closed_now)
        }
        holder.tvOperator.text = "${station.operatorName} · $openText"

        val statusColor = ContextCompat.getColor(context, ChargingFormat.colorFor(summary.availability))
        holder.viewStatusDot.backgroundTintList = ColorStateList.valueOf(statusColor)
        holder.tvAvailability.setTextColor(statusColor)
        holder.tvAvailability.text = ChargingFormat.availability(context, summary)

        holder.tvWait.visibility =
            if (summary.availability == StationAvailability.UNAVAILABLE) View.GONE else View.VISIBLE
        holder.tvWait.text = ChargingFormat.waitTime(context, summary.waitMinutes)

        holder.tvConnectors.text = ChargingFormat.connectors(summary)
        holder.tvSpeedPrice.text = context.getString(
            R.string.station_up_to_power, ChargingFormat.power(summary.maxPowerKw)
        ) + " · " + context.getString(R.string.station_price_from, ChargingFormat.price(summary.minPricePerKwh))

        holder.itemView.setOnClickListener { onStationClick(summary) }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<StationSummary>() {
            override fun areItemsTheSame(oldItem: StationSummary, newItem: StationSummary) =
                oldItem.station.id == newItem.station.id

            override fun areContentsTheSame(oldItem: StationSummary, newItem: StationSummary) =
                oldItem == newItem
        }
    }
}
