package com.example.evcarui.charging

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.evcarui.R
import com.example.evcarui.applySystemBarInsetsAsPadding
import kotlinx.coroutines.launch

/** Finished, cancelled and expired sessions, newest first, with totals of what was paid. */
class ChargingHistoryActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_charging_history)
        findViewById<View>(R.id.historyMain).applySystemBarInsetsAsPadding()
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }

        val adapter = ChargingHistoryAdapter { session ->
            startActivity(ChargingSessionActivity.intent(this, session.id))
        }
        findViewById<RecyclerView>(R.id.rvHistory).apply {
            layoutManager = LinearLayoutManager(this@ChargingHistoryActivity)
            this.adapter = adapter
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ChargingSessionRepository.observeHistory(this@ChargingHistoryActivity).collect { sessions ->
                    adapter.submitList(sessions)
                    findViewById<View>(R.id.tvHistoryEmpty).visibility =
                        if (sessions.isEmpty()) View.VISIBLE else View.GONE

                    val paid = sessions.filter { it.status == SessionStatus.PAID }
                    findViewById<TextView>(R.id.tvTotalSessions).text = String.format(java.util.Locale.getDefault(), "%d", paid.size)
                    findViewById<TextView>(R.id.tvTotalEnergy).text = getString(
                        R.string.session_value_kwh, ChargingFormat.energy(paid.sumOf { it.energyKwh ?: 0.0 })
                    )
                    findViewById<TextView>(R.id.tvTotalSpent).text = getString(
                        R.string.session_value_rm, ChargingFormat.price(paid.sumOf { it.total ?: 0.0 })
                    )
                }
            }
        }
    }
}
