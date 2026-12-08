package com.example.evcarui.charging

import android.content.Context
import android.content.res.Configuration
import org.osmdroid.config.Configuration as OsmConfiguration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File

/** Shared OpenStreetMap (osmdroid) setup for the stations map and the route map. */
object MapSupport {

    /** osmdroid must know where to cache tiles and how to identify itself to OpenStreetMap. Call before setContentView. */
    fun configure(context: Context) {
        val app = context.applicationContext
        OsmConfiguration.getInstance().apply {
            load(app, app.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
            userAgentValue = app.packageName
            osmdroidBasePath = File(app.cacheDir, "osmdroid")
            osmdroidTileCache = File(app.cacheDir, "osmdroid/tiles")
        }
    }

    /** Standard tiles and controls; darker tiles in dark mode. */
    fun setUp(mapView: MapView) {
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
        val night = (mapView.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        if (night) mapView.overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
    }
}
