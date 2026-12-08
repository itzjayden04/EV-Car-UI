package com.example.evcarui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

/**
 * Shows activity records in the Activity Logs list.
 *
 * A ListAdapter compares old and new lists (DiffUtil), so when the database
 * changes only the affected rows are redrawn. Call [submitList] with new data.
 */
class ActivityLogAdapter :
    ListAdapter<ActivityLog, ActivityLogAdapter.ActivityViewHolder>(DIFF_CALLBACK) {

    // ViewHolder: Holds references to the item views
    class ActivityViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvActivityIcon: TextView = itemView.findViewById(R.id.tvActivityIcon)
        val tvActivityName: TextView = itemView.findViewById(R.id.tvActivityName)
        val tvActivityTime: TextView = itemView.findViewById(R.id.tvActivityTime)
        val tvActivityStatus: TextView = itemView.findViewById(R.id.tvActivityStatus)
    }

    // Create a new activity item view
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ActivityViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_activity_log, parent, false)
        return ActivityViewHolder(view)
    }

    // Display activity information in each item
    override fun onBindViewHolder(holder: ActivityViewHolder, position: Int) {
        val currentActivity = getItem(position)
        holder.tvActivityIcon.text = currentActivity.icon
        holder.tvActivityName.text = currentActivity.activityName
        holder.tvActivityTime.text = currentActivity.activityTime
        holder.tvActivityStatus.text = currentActivity.activityStatus
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<ActivityLog>() {
            override fun areItemsTheSame(oldItem: ActivityLog, newItem: ActivityLog) =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: ActivityLog, newItem: ActivityLog) =
                oldItem == newItem
        }
    }
}
