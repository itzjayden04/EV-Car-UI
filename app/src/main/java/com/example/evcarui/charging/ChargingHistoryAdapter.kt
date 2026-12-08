package com.example.evcarui.charging

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.evcarui.R
import com.example.evcarui.data.ChargingSessionEntity

/** Rows of Charging History; tapping one opens its receipt. */
class ChargingHistoryAdapter(
    private val onClick: (ChargingSessionEntity) -> Unit
) : ListAdapter<ChargingSessionEntity, ChargingHistoryAdapter.ViewHolder>(DIFF) {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val station: TextView = view.findViewById(R.id.tvHistoryStation)
        val whenText: TextView = view.findViewById(R.id.tvHistoryWhen)
        val detail: TextView = view.findViewById(R.id.tvHistoryDetail)
        val total: TextView = view.findViewById(R.id.tvHistoryTotal)
        val status: TextView = view.findViewById(R.id.tvHistoryStatus)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_charging_history, parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val s = getItem(position)
        val context = holder.itemView.context
        val charger = "${s.connector.displayName} ${ChargingFormat.power(s.powerKw)} kW"

        holder.station.text = s.stationName
        holder.whenText.text = ChargingFormat.dateTime(context, s.startedAt ?: s.createdAt)
        holder.detail.text = s.energyKwh?.let {
            context.getString(
                R.string.history_item_detail,
                context.getString(R.string.session_value_kwh, ChargingFormat.energy(it)), charger
            )
        } ?: context.getString(R.string.history_item_detail, s.chargerLabel, charger)
        holder.total.text = s.total?.let { context.getString(R.string.session_value_rm, ChargingFormat.price(it)) }
            ?: context.getString(R.string.history_no_charge)
        holder.status.setText(ChargingFormat.statusText(s.status))
        holder.status.setTextColor(ContextCompat.getColor(context, ChargingFormat.colorFor(s.status)))
        holder.itemView.setOnClickListener { onClick(s) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<ChargingSessionEntity>() {
            override fun areItemsTheSame(a: ChargingSessionEntity, b: ChargingSessionEntity) = a.id == b.id
            override fun areContentsTheSame(a: ChargingSessionEntity, b: ChargingSessionEntity) = a == b
        }
    }
}
