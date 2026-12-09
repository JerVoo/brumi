package app.brumi.trip

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import app.brumi.core.model.GeoPoint
import app.brumi.core.navigation.LocationFix
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Own position from the platform location service (no Google Play services needed). Only used while the app is open. */
@Singleton
class LocationSource
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val manager = context.getSystemService(LocationManager::class.java)
        private var last: GeoPoint? = null

        fun hasPermission(): Boolean =
            listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }

        @SuppressLint("MissingPermission")
        fun lastKnown(): GeoPoint? {
            if (!hasPermission()) return last
            val fromSystem =
                manager.allProviders
                    .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
                    .maxByOrNull { it.time }
                    ?.let { GeoPoint(it.latitude, it.longitude) }
            return fromSystem ?: last
        }

        /** Start point for routes and the home map: the own position inside the v1 region, otherwise a demo point. */
        fun startPoint(): StartPoint {
            val own = lastKnown()
            return if (own != null &&
                inRegion(own)
            ) {
                StartPoint(own, isDemo = false)
            } else {
                StartPoint(DEMO_START, isDemo = true)
            }
        }

        /**
         * Position updates about once a second, starting with the last known position so a car that stands
         * still still gets its first instruction. Ends at once without permission.
         */
        @SuppressLint("MissingPermission")
        fun fixes(): Flow<LocationFix> =
            callbackFlow {
                if (!hasPermission()) {
                    close()
                    return@callbackFlow
                }
                val listener =
                    LocationListener { l ->
                        val point = GeoPoint(l.latitude, l.longitude)
                        last = point
                        trySend(
                            LocationFix(point, l.speed.toDouble(), if (l.hasBearing()) l.bearing.toDouble() else null),
                        )
                    }
                lastKnown()?.let { trySend(LocationFix(it, speedMps = 0.0)) }
                manager
                    .getProviders(true)
                    .filter {
                        it == LocationManager.GPS_PROVIDER ||
                            it == LocationManager.NETWORK_PROVIDER ||
                            it == LocationManager.FUSED_PROVIDER
                    }.forEach {
                        manager.requestLocationUpdates(it, 1_000L, 0f, listener, Looper.getMainLooper())
                    }
                awaitClose { manager.removeUpdates(listener) }
            }

        data class StartPoint(val point: GeoPoint, val isDemo: Boolean)

        companion object {
            /** Utrecht Centraal: used when the own position is unknown or outside the region. */
            val DEMO_START = GeoPoint(52.0894, 5.1101)

            fun inRegion(p: GeoPoint) = p.lat in 49.4..55.1 && p.lon in 2.5..15.1
        }
    }
