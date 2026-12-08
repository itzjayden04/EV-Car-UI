package com.example.evcarui.charging

import android.content.Context
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.evcarui.R
import com.example.evcarui.data.ChargerEntity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Dialogs shared by the station details and the session screen. */
object SessionDialogs {

    private val TARGETS = listOf(50, 60, 70, 80, 90, 100)

    /** Asks how far to charge; only targets above the current battery are offered. */
    fun pickTarget(context: Context, batteryPercent: Double, onPicked: (Int) -> Unit) {
        val options = TARGETS.filter { it > batteryPercent }
        if (options.isEmpty()) {
            Toast.makeText(context, R.string.session_battery_full, Toast.LENGTH_SHORT).show()
            return
        }
        val default = ChargingSessionRepository.DEFAULT_TARGET_PERCENT
        val labels = options.map {
            if (it == default) context.getString(R.string.session_target_recommended, it)
            else context.getString(R.string.session_target_option, it)
        }.toTypedArray()
        var selected = options.indexOf(default).takeIf { it >= 0 } ?: 0

        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.session_target_title, ChargingFormat.percent(batteryPercent)))
            .setSingleChoiceItems(labels, selected) { _, which -> selected = which }
            .setPositiveButton(R.string.station_start_charging) { _, _ -> onPicked(options[selected]) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Lets the user choose among free chargers; skips the dialog when there is only one. */
    fun pickCharger(context: Context, chargers: List<ChargerEntity>, onPicked: (ChargerEntity) -> Unit) {
        when (chargers.size) {
            0 -> Toast.makeText(context, R.string.station_no_free_chargers, Toast.LENGTH_SHORT).show()
            1 -> onPicked(chargers.single())
            else -> {
                val labels = chargers.map {
                    context.getString(
                        R.string.station_charger_option,
                        it.connector.displayName, ChargingFormat.power(it.powerKw),
                        it.label, ChargingFormat.price(it.pricePerKwh)
                    )
                }.toTypedArray()
                MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.station_choose_charger)
                    .setItems(labels) { _, which -> onPicked(chargers[which]) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }

    fun confirm(context: Context, title: Int, message: Int, confirm: Int, onConfirm: () -> Unit): AlertDialog =
        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(confirm) { _, _ -> onConfirm() }
            .setNegativeButton(R.string.session_keep, null)
            .show()
}
