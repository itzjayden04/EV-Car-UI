package com.example.evcarui.charging

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.evcarui.R
import com.example.evcarui.VehicleStateRepository
import com.example.evcarui.applySystemBarInsetsAsPadding
import com.example.evcarui.data.ChargingSessionEntity
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/**
 * Follows one session through its lifecycle: reservation countdown, live charging,
 * payment and receipt. The screen ticks every second; [ChargingSessionRepository.sync]
 * expires the reservation or completes the charge when the time comes.
 */
class ChargingSessionActivity : AppCompatActivity() {

    private var sessionId = -1L
    private var session: ChargingSessionEntity? = null
    /** Static parts (summary rows, payment options) are only rebuilt when the session changes. */
    private var renderedSession: ChargingSessionEntity? = null
    private var busy = false
    /** Radio-button view id → payment method. */
    private val paymentOptions = mutableMapOf<Int, PaymentMethod>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_charging_session)
        findViewById<View>(R.id.sessionMain).applySystemBarInsetsAsPadding()
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }

        sessionId = intent.getLongExtra(EXTRA_SESSION_ID, -1L)
        setUpPaymentMethods()
        setUpActions()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ChargingSessionRepository.observe(this@ChargingSessionActivity, sessionId)
                    .combine(ticker()) { session, now -> session to now }
                    .collect { (current, now) ->
                        if (current == null) {
                            Toast.makeText(this@ChargingSessionActivity, R.string.session_error_not_found, Toast.LENGTH_SHORT).show()
                            finish()
                            return@collect
                        }
                        if (current.status == SessionStatus.RESERVED || current.status == SessionStatus.CHARGING) {
                            // Expires / completes the session in the database; the flow then re-emits
                            ChargingSessionRepository.sync(this@ChargingSessionActivity, now)
                        }
                        session = current
                        render(current, now)
                    }
            }
        }
    }

    private fun ticker(): Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }

    // ---------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------

    private fun setUpActions() {
        findViewById<MaterialButton>(R.id.btnStartReserved).setOnClickListener {
            SessionDialogs.pickTarget(this, VehicleStateRepository(this).batteryPercent) { target ->
                perform { ChargingSessionRepository.startReserved(this, sessionId, target) }
            }
        }
        findViewById<MaterialButton>(R.id.btnCancelReservation).setOnClickListener {
            SessionDialogs.confirm(
                this, R.string.session_cancel_confirm_title, R.string.session_cancel_confirm_message,
                R.string.session_cancel_confirm
            ) { perform { ChargingSessionRepository.cancelReservation(this, sessionId) } }
        }
        findViewById<MaterialButton>(R.id.btnStopCharging).setOnClickListener {
            SessionDialogs.confirm(
                this, R.string.session_stop_confirm_title, R.string.session_stop_confirm_message,
                R.string.session_stop_confirm
            ) { perform { ChargingSessionRepository.stopCharging(this, sessionId) } }
        }
        findViewById<MaterialButton>(R.id.btnPay).setOnClickListener {
            val checked = findViewById<RadioGroup>(R.id.rgPaymentMethod).checkedRadioButtonId
            val method = paymentOptions[checked] ?: PaymentMethod.CARD
            perform { ChargingSessionRepository.pay(this, sessionId, method) }
        }
        findViewById<MaterialButton>(R.id.btnDone).setOnClickListener { finish() }
        findViewById<MaterialButton>(R.id.btnViewHistory).setOnClickListener {
            startActivity(Intent(this, ChargingHistoryActivity::class.java))
            finish()
        }
        findViewById<MaterialButton>(R.id.btnFindAnother).setOnClickListener {
            startActivity(Intent(this, ChargingStationsActivity::class.java))
            finish()
        }
    }

    /** Runs one repository action; failures are explained, success shows in the next render. */
    private fun perform(action: suspend () -> SessionResult) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            try {
                val result = action()
                if (result is SessionResult.Failure) {
                    Toast.makeText(this@ChargingSessionActivity, result.message, Toast.LENGTH_LONG).show()
                }
            } finally {
                busy = false
            }
        }
    }

    private fun setUpPaymentMethods() {
        val group = findViewById<RadioGroup>(R.id.rgPaymentMethod)
        PaymentMethod.entries.forEach { method ->
            group.addView(RadioButton(this).apply {
                id = View.generateViewId()
                paymentOptions[id] = method
                text = method.displayName
                textSize = 15f
                setTextColor(ContextCompat.getColor(context, R.color.ev_text_primary))
                buttonTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.ev_purple))
                minHeight = (48 * resources.displayMetrics.density).toInt()
            })
        }
        group.check(group.getChildAt(0).id)
    }

    // ---------------------------------------------------------------------
    // Rendering
    // ---------------------------------------------------------------------

    private fun render(s: ChargingSessionEntity, now: Long) {
        findViewById<TextView>(R.id.tvSessionStation).text = s.stationName
        findViewById<TextView>(R.id.tvSessionCharger).text = getString(
            R.string.session_charger_line,
            s.chargerLabel, s.connector.displayName, ChargingFormat.power(s.powerKw), ChargingFormat.price(s.pricePerKwh)
        )
        val statusColor = ContextCompat.getColor(this, ChargingFormat.colorFor(s.status))
        findViewById<TextView>(R.id.tvSessionStatus).apply {
            setText(ChargingFormat.statusText(s.status))
            setTextColor(statusColor)
        }

        show(R.id.groupReserved, s.status == SessionStatus.RESERVED)
        show(R.id.groupCharging, s.status == SessionStatus.CHARGING)
        show(R.id.groupSummary, s.status == SessionStatus.COMPLETED || s.status == SessionStatus.PAID)
        show(R.id.groupEnded, s.status == SessionStatus.CANCELLED || s.status == SessionStatus.EXPIRED)

        when (s.status) {
            SessionStatus.RESERVED -> renderReserved(s, now)
            SessionStatus.CHARGING -> renderCharging(s, now)
            SessionStatus.COMPLETED, SessionStatus.PAID -> if (s != renderedSession) renderSummary(s)
            SessionStatus.CANCELLED, SessionStatus.EXPIRED -> findViewById<TextView>(R.id.tvEndedMessage).setText(
                if (s.status == SessionStatus.CANCELLED) R.string.session_cancelled_message
                else R.string.session_expired_message
            )
        }
        renderedSession = s
    }

    private fun renderReserved(s: ChargingSessionEntity, now: Long) {
        val expires = s.reservationExpiresAt ?: now
        val secondsLeft = ((expires - now + 999) / 1000).coerceAtLeast(0)
        findViewById<TextView>(R.id.tvCountdown).text =
            getString(R.string.session_countdown, (secondsLeft / 60).toInt(), (secondsLeft % 60).toInt())
        findViewById<TextView>(R.id.tvReservedUntil).text =
            getString(R.string.session_reserved_until, ChargingFormat.time(this, expires))
        findViewById<TextView>(R.id.tvReservedFee).text =
            getString(R.string.session_reserved_fee, ChargingFormat.price(PaymentCalculator.RESERVATION_FEE_RM))
    }

    private fun renderCharging(s: ChargingSessionEntity, now: Long) {
        val state = ChargingSessionRepository.liveState(s, now) ?: return
        val target = s.targetBatteryPercent ?: 100

        findViewById<TextView>(R.id.tvLiveBattery).text =
            getString(R.string.session_target_option, ChargingFormat.percent(state.batteryPercent))
        findViewById<TextView>(R.id.tvLiveTarget).text = getString(R.string.session_target, target)
        findViewById<ProgressBar>(R.id.pbLiveBattery).progress = (state.batteryPercent * 10).toInt()
        findViewById<TextView>(R.id.tvLivePower).text =
            getString(R.string.session_value_kw, ChargingFormat.power(Math.round(state.powerKw * 10) / 10.0))
        findViewById<TextView>(R.id.tvLiveEnergy).text =
            getString(R.string.session_value_kwh, ChargingFormat.energy(state.energyKwh))
        val costSoFar = PaymentCalculator.calculate(state.energyKwh, s.pricePerKwh, s.wasReserved).total
        findViewById<TextView>(R.id.tvLiveCost).text = getString(R.string.session_value_rm, ChargingFormat.price(costSoFar))

        val minutesLeft = ChargingSimulator.simulatedMinutes(ChargingSessionRepository.expectedEnd(s) - now)
        findViewById<TextView>(R.id.tvLiveTimeLeft).text =
            if (state.reachedTarget) getString(R.string.session_target_reached)
            else ChargingFormat.duration(this, minutesLeft)
    }

    private fun renderSummary(s: ChargingSessionEntity) {
        val paid = s.status == SessionStatus.PAID
        show(R.id.cardReceipt, paid)
        show(R.id.groupPayment, !paid)
        show(R.id.groupPaidActions, paid)

        val energy = s.energyKwh ?: 0.0
        val payment = PaymentCalculator.calculate(energy, s.pricePerKwh, s.wasReserved)
        val container = findViewById<LinearLayout>(R.id.containerSummary)
        container.removeAllViews()
        addRow(
            container, getString(R.string.session_row_battery),
            getString(
                R.string.session_row_battery_value,
                ChargingFormat.percent(s.startBatteryPercent ?: 0.0), ChargingFormat.percent(s.endBatteryPercent ?: 0.0)
            )
        )
        addRow(container, getString(R.string.session_row_duration), ChargingFormat.duration(this, s.chargingMinutes ?: 0.0))
        container.addView(layoutInflater.inflate(R.layout.item_divider, container, false))
        addRow(
            container,
            getString(R.string.session_row_energy, ChargingFormat.energy(energy), ChargingFormat.price(s.pricePerKwh)),
            rm(payment.energyCost)
        )
        if (payment.reservationFee > 0) addRow(container, getString(R.string.session_row_reservation), rm(payment.reservationFee))
        addRow(container, getString(R.string.session_row_subtotal), rm(payment.subtotal))
        addRow(container, getString(R.string.session_row_sst), rm(payment.sst))
        container.addView(layoutInflater.inflate(R.layout.item_divider, container, false))
        addRow(container, getString(R.string.session_row_total), rm(s.total ?: payment.total), emphasise = true)

        findViewById<MaterialButton>(R.id.btnPay).text =
            getString(R.string.session_pay, ChargingFormat.price(s.total ?: payment.total))

        if (paid) {
            findViewById<TextView>(R.id.tvReceiptReference).text =
                getString(R.string.session_receipt_reference, s.paymentReference.orEmpty())
            val method = PaymentMethod.entries.firstOrNull { it.name == s.paymentMethod }?.displayName.orEmpty()
            findViewById<TextView>(R.id.tvReceiptPaidWith).text =
                getString(R.string.session_receipt_paid_with, method, ChargingFormat.dateTime(this, s.paidAt ?: 0L))
        }
    }

    private fun addRow(container: LinearLayout, label: String, value: String, emphasise: Boolean = false) {
        val row = layoutInflater.inflate(R.layout.item_summary_row, container, false)
        row.findViewById<TextView>(R.id.tvRowLabel).apply {
            text = label
            if (emphasise) {
                setTextColor(ContextCompat.getColor(context, R.color.ev_text_primary))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                textSize = 16f
            }
        }
        row.findViewById<TextView>(R.id.tvRowValue).apply {
            text = value
            if (emphasise) {
                setTextColor(ContextCompat.getColor(context, R.color.ev_purple))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                textSize = 18f
            }
        }
        container.addView(row)
    }

    private fun rm(value: Double) = getString(R.string.session_value_rm, ChargingFormat.price(value))

    private fun show(id: Int, visible: Boolean) {
        findViewById<View>(id).visibility = if (visible) View.VISIBLE else View.GONE
    }

    companion object {
        private const val EXTRA_SESSION_ID = "session_id"

        fun intent(context: Context, sessionId: Long): Intent =
            Intent(context, ChargingSessionActivity::class.java).putExtra(EXTRA_SESSION_ID, sessionId)
    }
}
