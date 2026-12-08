package com.example.evcarui.charging

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Where the position used for distances came from. */
enum class LocationSource {
    /** The device's real position. */
    DEVICE,

    /** Location permission was not granted. */
    DEMO_NO_PERMISSION,

    /** Permission granted, but no position could be obtained (e.g. location off). */
    DEMO_UNAVAILABLE,

    /** The device is far outside the demo area (e.g. the emulator's default position in California). */
    DEMO_TOO_FAR
}

data class UserLocation(val position: LatLng, val source: LocationSource)

/**
 * Gets the user's position without Google Play Services, using Android's own
 * LocationManager. Falls back to a fixed demo position (KL Sentral) so the
 * charging screens always work.
 */
object LocationProvider {

    /** Demo stations cover Peninsular Malaysia; positions outside it fall back to KL Sentral. */
    fun isInDemoArea(position: LatLng): Boolean =
        position.latitude in 1.2..6.8 && position.longitude in 99.6..104.6

    private const val TIMEOUT_MILLIS = 8_000L

    val demoLocation = LatLng(DemoStations.DEMO_LATITUDE, DemoStations.DEMO_LONGITUDE)

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun currentLocation(context: Context): UserLocation {
        if (!hasPermission(context)) return demo(LocationSource.DEMO_NO_PERMISSION)

        val location = requestCurrentLocation(context) ?: lastKnownLocation(context)
            ?: return demo(LocationSource.DEMO_UNAVAILABLE)

        val position = LatLng(location.latitude, location.longitude)
        return if (!isInDemoArea(position)) {
            demo(LocationSource.DEMO_TOO_FAR)
        } else {
            UserLocation(position, LocationSource.DEVICE)
        }
    }

    private fun demo(source: LocationSource) = UserLocation(demoLocation, source)

    /** Asks for one fresh position fix, giving up after [TIMEOUT_MILLIS]. */
    @SuppressLint("MissingPermission") // checked by hasPermission() before calling
    private suspend fun requestCurrentLocation(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = bestProvider(manager) ?: return null

        return withTimeoutOrNull(TIMEOUT_MILLIS) {
            suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationSignal()
                continuation.invokeOnCancellation { cancellation.cancel() }
                try {
                    LocationManagerCompat.getCurrentLocation(
                        manager, provider, cancellation, ContextCompat.getMainExecutor(context)
                    ) { location -> if (continuation.isActive) continuation.resume(location) }
                } catch (e: Exception) {
                    // SecurityException (permission revoked) or IllegalArgumentException
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun lastKnownLocation(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return try {
            manager.getProviders(true)
                .mapNotNull { manager.getLastKnownLocation(it) }
                .maxByOrNull { it.time }
        } catch (e: SecurityException) {
            null
        }
    }

    private fun bestProvider(manager: LocationManager): String? {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        return candidates.firstOrNull { name ->
            runCatching { manager.isProviderEnabled(name) }.getOrDefault(false)
        }
    }
}
