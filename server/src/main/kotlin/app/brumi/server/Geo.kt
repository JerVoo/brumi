package app.brumi.server

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
data class LatLon(val lat: Double, val lon: Double) {
    fun distanceTo(o: LatLon): Double {
        val dLat = rad(o.lat - lat)
        val dLon = rad(o.lon - lon)
        val a = sin(dLat / 2).let { it * it } + cos(rad(lat)) * cos(rad(o.lat)) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS * atan2(sqrt(a), sqrt(1 - a))
    }

    fun bearingTo(o: LatLon): Double {
        val y = sin(rad(o.lon - lon)) * cos(rad(o.lat))
        val x = cos(rad(lat)) * sin(rad(o.lat)) - sin(rad(lat)) * cos(rad(o.lat)) * cos(rad(o.lon - lon))
        return (atan2(y, x) * 180 / PI + 360) % 360
    }

    companion object {
        const val EARTH_RADIUS = 6_371_000.0

        fun rad(d: Double) = d * PI / 180
    }
}

/** A box in degrees, as `minLon,minLat,maxLon,maxLat`. */
data class BBox(val minLon: Double, val minLat: Double, val maxLon: Double, val maxLat: Double) {
    operator fun contains(p: LatLon) = p.lon in minLon..maxLon && p.lat in minLat..maxLat

    fun grow(meters: Double): BBox {
        val dLat = meters / 111_195.0
        val dLon = meters / (111_195.0 * cos(LatLon.rad((minLat + maxLat) / 2)))
        return BBox(minLon - dLon, minLat - dLat, maxLon + dLon, maxLat + dLat)
    }

    companion object {
        fun parse(s: String?): BBox? {
            val v = s?.split(',')?.mapNotNull { it.trim().toDoubleOrNull() } ?: return null
            if (v.size != 4 || v[0] >= v[2] || v[1] >= v[3]) return null
            return BBox(v[0], v[1], v[2], v[3])
        }

        fun around(points: List<LatLon>) =
            BBox(points.minOf { it.lon }, points.minOf { it.lat }, points.maxOf { it.lon }, points.maxOf { it.lat })
    }
}

/**
 * A route sent by the app (encoded polyline, precision 6), used to find what lies along it. Positions are
 * projected on the line to get their distance from the start and their offset from the road.
 */
class RouteLine(val points: List<LatLon>) {
    private val cumulative =
        DoubleArray(points.size).also { c -> for (i in 1 until points.size) c[i] = c[i - 1] + points[i - 1].distanceTo(points[i]) }
    val length: Double get() = cumulative.lastOrNull() ?: 0.0
    val bbox: BBox = BBox.around(points)

    data class Projection(val along: Double, val offset: Double, val bearing: Double)

    fun project(p: LatLon): Projection {
        var best: Projection? = null
        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val k = cos(LatLon.rad(a.lat))
            val bx = (b.lon - a.lon) * k
            val by = b.lat - a.lat
            val px = (p.lon - a.lon) * k
            val py = p.lat - a.lat
            val len2 = bx * bx + by * by
            val t = if (len2 == 0.0) 0.0 else ((px * bx + py * by) / len2).coerceIn(0.0, 1.0)
            val q = LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
            val offset = p.distanceTo(q)
            if (best == null || offset < best.offset) {
                best = Projection(cumulative[i] + (cumulative[i + 1] - cumulative[i]) * t, offset, a.bearingTo(b))
            }
        }
        return best ?: Projection(0.0, p.distanceTo(points.first()), 0.0)
    }

    companion object {
        fun decode(encoded: String, precision: Int = 6): RouteLine {
            val factor = Math.pow(10.0, precision.toDouble())
            val result = ArrayList<LatLon>()
            var index = 0
            var lat = 0
            var lon = 0
            while (index < encoded.length) {
                for (component in 0..1) {
                    var shift = 0
                    var value = 0
                    var b: Int
                    do {
                        require(index < encoded.length) { "Ongeldige route" }
                        b = encoded[index++].code - 63
                        value = value or ((b and 0x1f) shl shift)
                        shift += 5
                    } while (b >= 0x20)
                    val delta = if (value and 1 != 0) (value shr 1).inv() else value shr 1
                    if (component == 0) lat += delta else lon += delta
                }
                result += LatLon(lat / factor, lon / factor)
            }
            require(result.size >= 2) { "Route heeft te weinig punten" }
            return RouteLine(result)
        }
    }
}

/** Smallest angle between two headings, 0..180. */
fun headingDifference(a: Double, b: Double): Double {
    val d = ((a - b) % 360 + 360) % 360
    return if (d > 180) 360 - d else d
}
