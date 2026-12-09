package app.brumi.core.navigation

import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Route
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.min

/**
 * Drives along a route at the speeds the router expects, for demos on the emulator and for tests.
 * Every tick drives one second of the trip times [speedUp]; [tickMillis] is the wait between ticks.
 * The reported speed stays realistic.
 */
class RouteSimulator(
    private val route: Route,
    private val speedUp: Double = 1.0,
    private val tickMillis: Long = 1_000,
) {
    fun fixes(startMeters: Double = 0.0): Flow<LocationFix> =
        flow {
            val cumulative = DoubleArray(route.points.size)
            for (i in 1 until route.points.size) {
                cumulative[i] =
                    cumulative[i - 1] + route.points[i - 1].distanceTo(route.points[i])
            }
            var along = startMeters
            val total = cumulative.last()
            while (true) {
                val segment = segmentAt(cumulative, along)
                val speed = speedAt(segment)
                emit(LocationFix(pointAt(cumulative, segment, along), speed, bearingAt(segment)))
                if (along >= total) break
                delay(tickMillis)
                along = min(total, along + speed * speedUp)
            }
        }

    private fun segmentAt(c: DoubleArray, along: Double): Int {
        var i = 0
        while (i < c.lastIndex - 1 && c[i + 1] < along) i++
        return i
    }

    private fun pointAt(c: DoubleArray, i: Int, along: Double): GeoPoint {
        val len = c[i + 1] - c[i]
        val t = if (len <= 0) 0.0 else ((along - c[i]) / len).coerceIn(0.0, 1.0)
        return route.points[i].lerp(route.points[i + 1], t)
    }

    private fun bearingAt(i: Int) = route.points[i].bearingTo(route.points[i + 1])

    /** Expected speed on the stretch containing segment [i], from the router's times; 50 km/h if unknown. */
    private fun speedAt(i: Int): Double {
        val m = route.maneuvers.lastOrNull { it.shapeIndex <= i }
        return if (m != null &&
            m.durationSeconds > 0 &&
            m.lengthMeters > 0
        ) {
            m.lengthMeters / m.durationSeconds
        } else {
            50 / 3.6
        }
    }
}
