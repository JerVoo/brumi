package app.brumi.server.reports

import app.brumi.server.LatLon
import kotlinx.serialization.Serializable
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * The report types; [key] matches `ReportType.key` in the app. [lifetime] is how long a report stays
 * visible without confirmation; every "staat er nog" adds half of it again.
 */
enum class ReportKind(val key: String, val lifetime: Duration, val enforcement: Boolean = false) {
    SPEED_CAMERA("flitser", 2.hours, enforcement = true),
    TRAFFIC_JAM("file", 30.minutes),
    POLICE("politie", 90.minutes, enforcement = true),
    ACCIDENT("ongeluk", 90.minutes),
    HAZARD("gevaar", 1.hours),
    ROADWORK("werk", 8.hours),
    AVERAGE_SPEED_CHECK("traject", 1.days, enforcement = true),
    STOPPED_VEHICLE("stil", 45.minutes),
    BAD_ROAD("wegdek", 7.days),
    ROAD_CLOSED("dicht", 6.hours),
    BREAKDOWN("pech", 1.hours),
    ;

    companion object {
        fun fromKey(key: String?): ReportKind? = entries.firstOrNull { it.key == key }
    }
}

/**
 * A report as stored. [deviceKey] is a keyed hash of the app's random install id: it is only used for rate
 * limits, votes and the trust score, and disappears with the report itself (no trip history is kept).
 */
data class StoredReport(
    val id: String,
    val kind: ReportKind,
    val subtype: String?,
    val position: LatLon,
    val heading: Double?,
    val createdAt: Long,
    val expiresAt: Long,
    val confirmations: Int = 0,
    val denials: Int = 0,
    val deviceKey: String,
    val source: String = "user",
) {
    fun toDto() =
        ReportDto(
            id = id,
            type = kind.key,
            subtype = subtype,
            lat = position.lat,
            lon = position.lon,
            heading = heading,
            createdAt = createdAt,
            expiresAt = expiresAt,
            confirmations = confirmations,
            denials = denials,
            source = source,
        )
}

/** A fixed or average-speed camera from open data (OpenStreetMap). */
data class SpeedCamera(
    val id: String,
    val position: LatLon,
    val heading: Double?,
    val limitKmh: Int?,
    /** "vast", "roodlicht", "roodlicht-snelheid" or "traject". */
    val kind: String,
    val source: String,
    /** End of an average speed check section. */
    val end: LatLon? = null,
)

@Serializable
data class ReportDto(
    val id: String,
    val type: String,
    val subtype: String? = null,
    val lat: Double,
    val lon: Double,
    val heading: Double? = null,
    val createdAt: Long,
    val expiresAt: Long,
    val confirmations: Int = 0,
    val denials: Int = 0,
    val source: String = "user",
    /** Fixed cameras and sections: the limit that is enforced. */
    val limitKmh: Int? = null,
    /** Average speed check: where the section ends. */
    val endLat: Double? = null,
    val endLon: Double? = null,
)

@Serializable
data class SubtypeChange(val subtype: String? = null)

@Serializable
data class NewReport(
    val type: String,
    val subtype: String? = null,
    val lat: Double,
    val lon: Double,
    val heading: Double? = null,
)

/** A report or camera along a route, with its distance from the start of the route. */
@Serializable
data class AlongItem(val report: ReportDto, val alongMeters: Double, val endAlongMeters: Double? = null)

/** Storage for reports, votes, trust scores and cameras: PostgreSQL/PostGIS in production, memory in tests. */
interface ReportStore {
    fun insert(report: StoredReport)

    fun get(id: String): StoredReport?

    fun update(report: StoredReport)

    fun delete(id: String)

    /** Reports that have not expired in the box. */
    fun active(box: app.brumi.server.BBox, now: Long): List<StoredReport>

    /** All reports, newest first, for the admin page. */
    fun all(limit: Int): List<StoredReport>

    /** Removes reports that expired more than [graceMillis] ago. Returns how many. */
    fun purge(now: Long, graceMillis: Long): Int

    fun countByDeviceSince(deviceKey: String, since: Long): Int

    /** Records a vote; false when this device already voted on the report. */
    fun vote(reportId: String, deviceKey: String): Boolean

    fun trust(deviceKey: String): Int

    fun adjustTrust(deviceKey: String, delta: Int)

    fun replaceCameras(source: String, cameras: List<SpeedCamera>)

    fun cameras(box: app.brumi.server.BBox): List<SpeedCamera>
}
