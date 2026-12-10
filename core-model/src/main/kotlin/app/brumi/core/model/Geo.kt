package app.brumi.core.model

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A WGS84 position in degrees. */
data class GeoPoint(val lat: Double, val lon: Double) {
    /** Great-circle distance in metres. */
    fun distanceTo(other: GeoPoint): Double {
        val dLat = (other.lat - lat).toRad()
        val dLon = (other.lon - lon).toRad()
        val a =
            sin(dLat / 2).let { it * it } + cos(lat.toRad()) * cos(other.lat.toRad()) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Initial bearing towards [other] in degrees, 0 = north, clockwise. */
    fun bearingTo(other: GeoPoint): Double {
        val y = sin((other.lon - lon).toRad()) * cos(other.lat.toRad())
        val x =
            cos(lat.toRad()) * sin(other.lat.toRad()) -
                sin(lat.toRad()) * cos(other.lat.toRad()) * cos((other.lon - lon).toRad())
        return (atan2(y, x).toDeg() + 360) % 360
    }

    /** The point [fraction] of the way towards [other] (linear; fine for short segments). */
    fun lerp(other: GeoPoint, fraction: Double) =
        GeoPoint(
            lat + (other.lat - lat) * fraction,
            lon + (other.lon - lon) * fraction,
        )

    companion object {
        const val EARTH_RADIUS = 6_371_000.0
    }
}

private fun Double.toRad() = this * PI / 180

private fun Double.toDeg() = this * 180 / PI

/** Country codes of the v1 region. Germany matters for the speed camera rule (StVO § 23 lid 1c). */
enum class Country { NL, BE, LU, DE, OTHER }

/** A search result or saved place. */
data class Place(
    val name: String,
    val detail: String,
    val point: GeoPoint,
    val country: Country = Country.OTHER,
)

/** One manoeuvre on a route. [shapeIndex] is the index in [Route.points] where it happens. */
data class RouteManeuver(
    val maneuver: Maneuver,
    val shapeIndex: Int,
    /** Road the driver turns onto, or a description such as "Afrit 16". */
    val road: String,
    val towards: String? = null,
    val exitNumber: String? = null,
    /** Spoken and written instruction text from the routing engine. */
    val text: String = "",
    /** Length of the stretch after this manoeuvre, in metres. */
    val lengthMeters: Double = 0.0,
    /** Expected time for that stretch, in seconds. */
    val durationSeconds: Double = 0.0,
    val onMotorway: Boolean = false,
    /** Turning onto a motorway via its on-ramp: [road] is the motorway ("A28"), [towards] its signed destinations. */
    val entersMotorway: Boolean = false,
    /** On a roundabout: which exit to take (1 = the first). */
    val roundaboutExit: Int? = null,
)

data class Route(
    val points: List<GeoPoint>,
    val maneuvers: List<RouteManeuver>,
    val lengthMeters: Double,
    val durationSeconds: Double,
    val destination: Place,
)
