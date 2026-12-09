package app.brumi.core.model

/** A report from a driver, or a fixed camera from open data, as the Brumi server sends it. */
data class RoadReport(
    val id: String,
    val type: ReportType,
    val subtype: String?,
    val point: GeoPoint,
    val heading: Double?,
    val confirmations: Int = 0,
    /** "user" for driver reports; anything else is open data and never asked about. */
    val source: String = "user",
    /** Fixed cameras and sections: the enforced limit. */
    val limitKmh: Int? = null,
    /** Average speed check: where the section ends. */
    val end: GeoPoint? = null,
) {
    val fromDriver: Boolean get() = source == "user"
}

/** Something on the route at [alongMeters] from the start of the route. */
data class RouteReport(val report: RoadReport, val alongMeters: Double, val endAlongMeters: Double? = null)

/** An incident, roadwork or closure from the road authority (NDW) on the route. */
data class TrafficEvent(
    val id: String,
    val type: ReportType,
    val description: String,
    val alongMeters: Double,
    val lengthMeters: Double,
    val point: GeoPoint,
)

/** One gantry of matrix signs on the route, left lane first. */
data class MatrixPortal(val alongMeters: Double, val point: GeoPoint, val road: String, val aspects: List<MatrixAspect>)

/** A slow stretch on the route. [jam] is a real queue; otherwise it is busy. */
data class JamStretch(
    val startAlongMeters: Double,
    val endAlongMeters: Double,
    val speedKmh: Int,
    val jam: Boolean,
    val delaySeconds: Int,
)

data class TrafficAlong(
    val events: List<TrafficEvent> = emptyList(),
    val portals: List<MatrixPortal> = emptyList(),
    val jams: List<JamStretch> = emptyList(),
) {
    /** Extra seconds for the jams that are still ahead of [alongMeters]. */
    fun delayAhead(alongMeters: Double): Int =
        jams.filter { it.endAlongMeters > alongMeters }.sumOf { jam ->
            val total = (jam.endAlongMeters - jam.startAlongMeters).coerceAtLeast(1.0)
            val left = (jam.endAlongMeters - maxOf(alongMeters, jam.startAlongMeters)).coerceIn(0.0, total)
            (jam.delaySeconds * left / total).toInt()
        }
}
