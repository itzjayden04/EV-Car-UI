package com.example.evcarui

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class ActivityLogsActivity : AppCompatActivity() {

    private lateinit var rvActivityLogs: RecyclerView
    private lateinit var tvEmptyLogs: TextView
    private lateinit var btnClearLogs: MaterialButton

    private val adapter = ActivityLogAdapter()

    /** Number of records currently shown; used in the confirmation message. */
    private var currentLogCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_logs)
        findViewById<View>(R.id.activityLogsMain).applySystemBarInsetsAsPadding()

        rvActivityLogs = findViewById(R.id.rvActivityLogs)
        tvEmptyLogs = findViewById(R.id.tvEmptyLogs)
        btnClearLogs = findViewById(R.id.btnClearLogs)

        rvActivityLogs.layoutManager = LinearLayoutManager(this)
        rvActivityLogs.adapter = adapter

        // Observe the database: the list (and empty state) update automatically
        // whenever records are added or cleared.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ActivityLogRepository.observeLogs(this@ActivityLogsActivity).collect { logs ->
                    showLogs(logs)
                }
            }
        }

        // Clear all saved activity records, after confirmation
        btnClearLogs.setOnClickListener { confirmClearLogs() }

        // Back button
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
    }

    private fun showLogs(logs: List<ActivityLog>) {
        currentLogCount = logs.size
        adapter.submitList(logs)

        val isEmpty = logs.isEmpty()
        rvActivityLogs.visibility = if (isEmpty) View.GONE else View.VISIBLE
        tvEmptyLogs.visibility = if (isEmpty) View.VISIBLE else View.GONE

        // Nothing to clear when the list is empty
        btnClearLogs.isEnabled = !isEmpty
        btnClearLogs.alpha = if (isEmpty) 0.5f else 1f
    }

    private fun confirmClearLogs() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.clear_logs_dialog_title)
            .setMessage(getString(R.string.clear_logs_dialog_message, currentLogCount))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.clear_logs_confirm) { _, _ -> clearLogs() }
            .show()
    }

    private fun clearLogs() {
        lifecycleScope.launch {
            val message = try {
                ActivityLogRepository.clearLogs(this@ActivityLogsActivity)
                R.string.logs_cleared
            } catch (e: Exception) {
                R.string.logs_clear_failed
            }
            // The list itself updates through the database observer above
            Toast.makeText(this@ActivityLogsActivity, message, Toast.LENGTH_SHORT).show()
        }
    }
}
