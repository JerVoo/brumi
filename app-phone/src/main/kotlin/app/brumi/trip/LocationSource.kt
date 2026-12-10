package app.brumi.trip

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import app.brumi.core.model.GeoPoint
import app.brumi.core.navigation.FixFilter
import app.brumi.core.navigation.LocationFix
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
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

        /** Ticks when the app comes back to the foreground: running position streams start afresh. */
        private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /**
         * The app is in front again. After a while in the background the last position can be far behind, and the
         * fix filter would hold the real one back as a jump: forget it and ask for a fresh position at once.
         */
        fun refresh() {
            refreshes.tryEmit(Unit)
        }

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
         *
         * Listens to GPS and, where the phone has one, the fused provider; the network provider only when neither is
         * there. Fixes go through a [FixFilter], so imprecise or impossible positions do not make the vehicle jump.
         */
        @SuppressLint("MissingPermission")
        fun fixes(): Flow<LocationFix> =
            callbackFlow {
                if (!hasPermission()) {
                    close()
                    return@callbackFlow
                }
                val filter = FixFilter()
                val listener =
                    LocationListener { l ->
                        val fix =
                            LocationFix(
                                point = GeoPoint(l.latitude, l.longitude),
                                speedMps = l.speed.toDouble(),
                                bearing = if (l.hasBearing()) l.bearing.toDouble() else null,
                                accuracyMeters = if (l.hasAccuracy()) l.accuracy.toDouble() else null,
                                timeMillis = l.elapsedRealtimeNanos / 1_000_000,
                            )
                        if (filter.accept(fix)) {
                            last = fix.point
                            trySend(fix)
                        }
                    }
                lastKnown()?.let { trySend(LocationFix(it, speedMps = 0.0)) }
                val sources = providers()
                sources.forEach {
                    manager.requestLocationUpdates(it, 1_000L, 0f, listener, Looper.getMainLooper())
                }
                val cancel = CancellationSignal()
                launch {
                    refreshes.collect {
                        filter.reset()
                        sources.forEach { provider ->
                            LocationManagerCompat.getCurrentLocation(
                                manager,
                                provider,
                                cancel,
                                ContextCompat.getMainExecutor(context),
                            ) { l -> l?.let(listener::onLocationChanged) }
                        }
                    }
                }
                awaitClose {
                    cancel.cancel()
                    manager.removeUpdates(listener)
                }
            }

        private fun providers(): List<String> {
            val enabled = manager.getProviders(true)
            val precise =
                listOf(LocationManager.GPS_PROVIDER, LocationManager.FUSED_PROVIDER).filter { it in enabled }
            return precise.ifEmpty { listOf(LocationManager.NETWORK_PROVIDER).filter { it in enabled } }
        }

        data class StartPoint(val point: GeoPoint, val isDemo: Boolean)

        companion object {
            /** Utrecht Centraal: used when the own position is unknown or outside the region. */
            val DEMO_START = GeoPoint(52.0894, 5.1101)

            fun inRegion(p: GeoPoint) = p.lat in 49.4..55.1 && p.lon in 2.5..15.1
        }
    }
