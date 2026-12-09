package app.brumi.ui.daynight

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import app.brumi.core.model.DayNightMode
import app.brumi.core.theme.daynight.SunCalculator
import kotlinx.coroutines.delay
import java.time.Instant

/** Centre of the Netherlands, used for sunrise and sunset until a location is known. */
private const val DEFAULT_LAT = 52.1
private const val DEFAULT_LON = 5.3
private const val RECHECK_MILLIS = 60_000L

/** Whether the night variant of the theme should be shown now. Re-evaluated every minute. */
@Composable
fun rememberIsNight(mode: DayNightMode): Boolean {
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current
    var sunDown by remember { mutableStateOf(isSunDownNow(context)) }
    LaunchedEffect(mode) {
        while (mode == DayNightMode.SUN) {
            sunDown = isSunDownNow(context)
            delay(RECHECK_MILLIS)
        }
    }
    return mode.isNight(sunIsDown = sunDown, systemDark = systemDark)
}

private fun isSunDownNow(context: Context): Boolean {
    val (lat, lon) = lastKnownLocation(context) ?: (DEFAULT_LAT to DEFAULT_LON)
    return SunCalculator.isSunDown(Instant.now(), lat, lon)
}

/** Last known position from any provider, without starting location updates. Null without permission. */
@SuppressLint("MissingPermission")
private fun lastKnownLocation(context: Context): Pair<Double, Double>? {
    val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    if (!granted) return null
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    return manager.allProviders
        .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
        ?.let { it.latitude to it.longitude }
}
