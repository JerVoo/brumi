package app.brumi.core.navigation

import app.brumi.core.model.GeoPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.time.format.DateTimeParseException

/** One recorded position; [epochMillis] is null when the track has no times. */
data class TrackPoint(val point: GeoPoint, val epochMillis: Long?)

/**
 * Plays back a recorded GPS track (GPX) as location fixes, with the recorded timing sped up by
 * [speedUp]. Tracks without times are driven at 50 km/h. Used to test rerouting and the Android Auto
 * review with real-world drives.
 */
class TrackReplay(
    private val track: List<TrackPoint>,
    private val speedUp: Double = 1.0,
) {
    fun fixes(): Flow<LocationFix> =
        flow {
            track.forEachIndexed { i, p ->
                val prev = track.getOrNull(i - 1)
                val next = track.getOrNull(i + 1)
                val seconds = prev?.let { secondsBetween(it, p) }
                val speed =
                    if (prev != null &&
                        seconds != null &&
                        seconds > 0
                    ) {
                        prev.point.distanceTo(p.point) / seconds
                    } else {
                        DEFAULT_SPEED
                    }
                val bearing = next?.let { p.point.bearingTo(it.point) } ?: prev?.point?.bearingTo(p.point)
                emit(LocationFix(p.point, speed, bearing))
                if (next != null) {
                    val wait = secondsBetween(p, next) ?: (p.point.distanceTo(next.point) / DEFAULT_SPEED)
                    delay((wait * 1_000 / speedUp).toLong().coerceIn(0, MAX_WAIT_MILLIS))
                }
            }
        }

    private fun secondsBetween(a: TrackPoint, b: TrackPoint): Double? {
        val ta = a.epochMillis ?: return null
        val tb = b.epochMillis ?: return null
        return (tb - ta) / 1_000.0
    }

    companion object {
        private const val DEFAULT_SPEED = 50 / 3.6
        private const val MAX_WAIT_MILLIS = 10_000L
        private val TRKPT =
            Regex(
                """<(?:trkpt|rtept)\b([^>]*)>(.*?)</(?:trkpt|rtept)>|<(?:trkpt|rtept)\b([^>]*)/>""",
                RegexOption.DOT_MATCHES_ALL,
            )
        private val LAT = Regex("""lat\s*=\s*["']([-\d.]+)["']""")
        private val LON = Regex("""lon\s*=\s*["']([-\d.]+)["']""")
        private val TIME = Regex("""<time>([^<]+)</time>""")

        /** Reads the track and route points of a GPX file. */
        fun parseGpx(gpx: String): List<TrackPoint> =
            TRKPT
                .findAll(gpx)
                .mapNotNull { m ->
                    val attrs = m.groupValues[1].ifEmpty { m.groupValues[3] }
                    val lat =
                        LAT
                            .find(attrs)
                            ?.groupValues
                            ?.get(1)
                            ?.toDoubleOrNull() ?: return@mapNotNull null
                    val lon =
                        LON
                            .find(attrs)
                            ?.groupValues
                            ?.get(1)
                            ?.toDoubleOrNull() ?: return@mapNotNull null
                    val time =
                        TIME.find(m.groupValues[2])?.groupValues?.get(1)?.let {
                            try {
                                Instant.parse(it.trim()).toEpochMilli()
                            } catch (_: DateTimeParseException) {
                                null
                            }
                        }
                    TrackPoint(GeoPoint(lat, lon), time)
                }.toList()
    }
}
