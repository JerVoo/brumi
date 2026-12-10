package app.brumi.server.reports

import app.brumi.server.LatLon
import app.brumi.server.Overpass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.slf4j.LoggerFactory
import java.time.Duration

/**
 * Fixed speed cameras (`highway=speed_camera`) and average speed checks (relations `enforcement=average_speed`
 * with a `from` and `to` node) from OpenStreetMap, for the Netherlands, Belgium and Luxembourg. Germany is left
 * out on purpose (StVO § 23 lid 1c). Refreshed once a day through the Overpass API.
 */
object OsmCameras {
    const val SOURCE = "osm"

    /** Not in Germany: StVO § 23 (1c). */
    private const val AREA = Overpass.BENELUX

    const val CAMERA_QUERY = """[out:json][timeout:180];$AREA node["highway"="speed_camera"](area.a);out;"""

    const val SECTION_QUERY =
        """[out:json][timeout:180];$AREA rel["enforcement"="average_speed"](area.a)->.r;.r out body;""" +
            """(node(r.r:"from");node(r.r:"to"););out;"""

    /** Red light cameras: the devices of `enforcement=traffic_signals` relations. */
    const val RED_LIGHT_QUERY =
        """[out:json][timeout:180];$AREA rel["enforcement"="traffic_signals"](area.a)->.r;node(r.r:"device");out;"""

    const val KIND_FIXED = "vast"
    const val KIND_RED_LIGHT = "roodlicht"
    const val KIND_RED_LIGHT_AND_SPEED = "roodlicht-snelheid"

    private val CARDINAL =
        listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

    /** OSM `direction`: degrees or a compass point; "forward"/"backward" and ranges are not usable here. */
    fun direction(tag: String?): Double? {
        val v = tag?.trim()?.uppercase() ?: return null
        v.toDoubleOrNull()?.let { return ((it % 360) + 360) % 360 }
        val i = CARDINAL.indexOf(v)
        return if (i >= 0) i * 22.5 else null
    }

    /** "100", "100 km/h"; "NL:urban" and the like are not a number and are dropped. */
    fun maxspeed(tag: String?): Int? = tag?.trim()?.substringBefore(' ')?.toIntOrNull()?.takeIf { it in 5..200 }

    private fun JsonObject.tags(): Map<String, String> =
        this["tags"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty()

    fun parseCameras(json: String): List<SpeedCamera> =
        Json.parseToJsonElement(json).jsonObject["elements"]?.jsonArray.orEmpty().mapNotNull { e ->
            val o = e.jsonObject
            val lat = o["lat"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val lon = o["lon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val tags = o.tags()
            val p = LatLon(lat, lon)
            SpeedCamera(
                id = ReportService.cameraId(SOURCE, p),
                position = p,
                heading = direction(tags["direction"] ?: tags["camera:direction"]),
                limitKmh = maxspeed(tags["maxspeed"]),
                kind = KIND_FIXED,
                source = SOURCE,
            )
        }

    /**
     * OSM often has one camera node per lane on a gantry: those become one camera. Cameras at the start or end
     * of an average speed section belong to that section and are dropped (the section warns already).
     */
    fun tidy(cameras: List<SpeedCamera>, sections: List<SpeedCamera>): List<SpeedCamera> {
        val ends = sections.flatMap { listOfNotNull(it.position, it.end) }
        val kept = mutableListOf<SpeedCamera>()
        cameras
            .filter { c -> ends.none { it.distanceTo(c.position) < SECTION_DEVICE_METERS } }
            .forEach { c ->
                val same = kept.indexOfFirst { it.position.distanceTo(c.position) < SAME_GANTRY_METERS }
                if (same < 0) {
                    kept += c
                } else {
                    val k = kept[same]
                    kept[same] = k.copy(heading = k.heading ?: c.heading, limitKmh = k.limitKmh ?: c.limitKmh)
                }
            }
        return kept
    }

    /** Positions of the nodes in an Overpass answer. */
    fun parseNodes(json: String): List<LatLon> =
        Json.parseToJsonElement(json).jsonObject["elements"]?.jsonArray.orEmpty().mapNotNull { e ->
            val o = e.jsonObject
            val lat = o["lat"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val lon = o["lon"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            LatLon(lat, lon)
        }

    /**
     * Marks the speed cameras that also check the red light, and adds the red light cameras that do not check
     * speed. A red light device next to a speed camera is usually the same box.
     */
    fun withRedLight(cameras: List<SpeedCamera>, redLight: List<LatLon>): List<SpeedCamera> {
        val both = cameras.map { c ->
            if (redLight.any { it.distanceTo(c.position) < SAME_BOX_METERS }) c.copy(kind = KIND_RED_LIGHT_AND_SPEED) else c
        }
        val alone = mutableListOf<SpeedCamera>()
        redLight
            .filter { d -> cameras.none { it.position.distanceTo(d) < SAME_BOX_METERS } }
            .forEach { d ->
                if (alone.none { it.position.distanceTo(d) < SAME_GANTRY_METERS }) {
                    alone +=
                        SpeedCamera(
                            id = ReportService.cameraId("$SOURCE-$KIND_RED_LIGHT", d),
                            position = d,
                            heading = null,
                            limitKmh = null,
                            kind = KIND_RED_LIGHT,
                            source = SOURCE,
                        )
                }
            }
        return both + alone
    }

    private const val SAME_BOX_METERS = 30.0
    private const val SAME_GANTRY_METERS = 50.0
    private const val SECTION_DEVICE_METERS = 80.0

    fun parseSections(json: String): List<SpeedCamera> {
        val elements = Json.parseToJsonElement(json).jsonObject["elements"]?.jsonArray.orEmpty().map { it.jsonObject }
        val nodes =
            elements
                .filter { it["type"]?.jsonPrimitive?.content == "node" }
                .associate { n ->
                    n["id"]!!.jsonPrimitive.longOrNull to LatLon(n["lat"]!!.jsonPrimitive.doubleOrNull!!, n["lon"]!!.jsonPrimitive.doubleOrNull!!)
                }
        return elements.filter { it["type"]?.jsonPrimitive?.content == "relation" }.mapNotNull { r ->
            val members = r["members"]?.jsonArray.orEmpty().map { it.jsonObject }
            fun node(role: String) =
                members
                    .firstOrNull { it["role"]?.jsonPrimitive?.content == role && it["type"]?.jsonPrimitive?.content == "node" }
                    ?.let { nodes[it["ref"]?.jsonPrimitive?.longOrNull] }
            val from = node("from") ?: return@mapNotNull null
            val to = node("to") ?: return@mapNotNull null
            if (from.distanceTo(to) < 200) return@mapNotNull null
            SpeedCamera(
                id = ReportService.cameraId("$SOURCE-traject", from),
                position = from,
                heading = from.bearingTo(to),
                limitKmh = maxspeed(r.tags()["maxspeed"]),
                kind = "traject",
                source = SOURCE,
                end = to,
            )
        }
    }
}

class OsmCameraImporter(
    private val store: ReportStore,
    private val overpassUrl: String = "https://overpass-api.de/api/interpreter",
) {
    private val log = LoggerFactory.getLogger(OsmCameraImporter::class.java)
    private val overpass = Overpass(overpassUrl)

    private fun query(q: String): String = overpass.query(q)

    fun refresh() {
        val cameras = OsmCameras.parseCameras(query(OsmCameras.CAMERA_QUERY))
        // Overpass asks clients to space their queries.
        Thread.sleep(10_000)
        val sections = OsmCameras.parseSections(query(OsmCameras.SECTION_QUERY))
        Thread.sleep(10_000)
        // Red light cameras are a bonus: without them the speed cameras still count.
        val redLight =
            runCatching { OsmCameras.parseNodes(query(OsmCameras.RED_LIGHT_QUERY)) }
                .onFailure { log.warn("OSM red light cameras failed", it) }
                .getOrDefault(emptyList())
        // Keep the last good set when a download comes back (nearly) empty.
        if (cameras.size < 100) throw IllegalStateException("Too few cameras from Overpass: ${cameras.size}")
        val fixed = OsmCameras.withRedLight(OsmCameras.tidy(cameras, sections), redLight)
        store.replaceCameras(OsmCameras.SOURCE, fixed + sections)
        log.info(
            "OSM: {} fixed cameras ({} nodes), {} red light devices, {} average speed sections",
            fixed.size,
            cameras.size,
            redLight.size,
            sections.size,
        )
    }

    /** Once a day; after a failure again after half an hour. */
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                val ok = runCatching { refresh() }.onFailure { log.warn("OSM camera import failed", it) }.isSuccess
                delay(if (ok) Duration.ofHours(24).toMillis() else Duration.ofMinutes(30).toMillis())
            }
        }
    }
}
