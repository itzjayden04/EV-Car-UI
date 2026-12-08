package com.example.evcarui.route

import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.evcarui.R
import com.example.evcarui.applySystemBarInsetsAsPadding
import com.example.evcarui.data.SavedRouteEntity
import com.example.evcarui.settings.SettingsRepository
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch

/** Saved routes (Room). Tap to plan again; ⋮ to rename, edit in the planner, or delete (with undo). */
class SavedRoutesActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_saved_routes)
        findViewById<View>(R.id.savedRoutesMain).applySystemBarInsetsAsPadding()
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnSavedPlanTrip).setOnClickListener {
            startActivity(Intent(this, RoutePlannerActivity::class.java))
            finish()
        }

        val settings = SettingsRepository(this)
        val adapter = SavedRouteAdapter(
            unit = { settings.distanceUnit },
            onClick = { planAgain(it) },
            onMore = { route, anchor -> showMenu(route, anchor) }
        )
        findViewById<RecyclerView>(R.id.rvSavedRoutes).apply {
            layoutManager = LinearLayoutManager(this@SavedRoutesActivity)
            this.adapter = adapter
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                SavedRouteRepository.observeAll(this@SavedRoutesActivity).collect { routes ->
                    adapter.submitList(routes)
                    findViewById<View>(R.id.groupSavedEmpty).visibility = if (routes.isEmpty()) View.VISIBLE else View.GONE
                }
            }
        }
    }

    /** Plans the saved trip again, leaving now, with the latest conditions. */
    private fun planAgain(route: SavedRouteEntity) {
        startActivity(SavedRouteRepository.toRequest(route).putInto(Intent(this, RouteResultActivity::class.java)))
    }

    private fun showMenu(route: SavedRouteEntity, anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, MENU_RENAME, 0, R.string.saved_route_rename)
            menu.add(0, MENU_EDIT, 1, R.string.saved_route_edit)
            menu.add(0, MENU_DELETE, 2, R.string.saved_route_delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_RENAME -> showRename(route)
                    MENU_EDIT -> startActivity(
                        RoutePlannerActivity.intent(this@SavedRoutesActivity, SavedRouteRepository.toRequest(route))
                    )
                    MENU_DELETE -> delete(route)
                }
                true
            }
        }.show()
    }

    private fun showRename(route: SavedRouteEntity) {
        val view = layoutInflater.inflate(R.layout.dialog_route_name, null)
        val layout = view.findViewById<TextInputLayout>(R.id.tilRouteName)
        val input = view.findViewById<TextInputEditText>(R.id.etRouteName)
        input.setText(route.name)
        input.selectAll()
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.saved_route_rename_title)
            .setView(view)
            .setPositiveButton(R.string.route_save_confirm, null)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val name = input.text?.toString().orEmpty().trim()
            when {
                name.isEmpty() -> layout.error = getString(R.string.route_name_required)
                name == route.name -> dialog.dismiss()
                else -> {
                    lifecycleScope.launch { SavedRouteRepository.rename(this@SavedRoutesActivity, route, name) }
                    dialog.dismiss()
                }
            }
        }
    }

    private fun delete(route: SavedRouteEntity) {
        lifecycleScope.launch {
            SavedRouteRepository.delete(this@SavedRoutesActivity, route)
            Snackbar.make(
                findViewById(R.id.savedRoutesMain), getString(R.string.saved_route_deleted, route.name), Snackbar.LENGTH_LONG
            ).setAction(R.string.saved_route_undo) {
                lifecycleScope.launch { SavedRouteRepository.restore(this@SavedRoutesActivity, route) }
            }.show()
        }
    }

    private companion object {
        const val MENU_RENAME = 1
        const val MENU_EDIT = 2
        const val MENU_DELETE = 3
    }
}
