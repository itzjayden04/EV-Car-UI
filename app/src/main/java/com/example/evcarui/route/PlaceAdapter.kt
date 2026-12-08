package com.example.evcarui.route

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.evcarui.R

/** Rows of the place picker. */
class PlaceAdapter(private val onClick: (Place) -> Unit) :
    ListAdapter<Place, PlaceAdapter.ViewHolder>(DIFF) {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.tvPlaceName)
        val detail: TextView = view.findViewById(R.id.tvPlaceDetail)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_place, parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val place = getItem(position)
        holder.name.text = place.name
        holder.detail.text = place.detail
        holder.detail.visibility = if (place.detail.isBlank()) View.GONE else View.VISIBLE
        holder.itemView.setOnClickListener { onClick(place) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Place>() {
            override fun areItemsTheSame(a: Place, b: Place) = a == b
            override fun areContentsTheSame(a: Place, b: Place) = a == b
        }
    }
}
