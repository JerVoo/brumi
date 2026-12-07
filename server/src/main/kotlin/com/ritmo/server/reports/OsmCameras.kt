package com.ritmo.server.reports

import com.ritmo.server.LatLon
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
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Fixed speed cameras (`highway=speed_camera`) and average speed checks (relations `enforcement=average_speed`
 * with a `from` and `to` node) from OpenStreetMap, for the Netherlands, Belgium and Luxembourg. Germany is left
 * out on purpose (StVO § 23 lid 1c). Refreshed once a day through the Overpass API.
 */
object OsmCameras {
    const val SOURCE = "osm"

    private const val AREA =
        """(area["ISO3166-1"="NL"][admin_level=2];area["ISO3166-1"="BE"][admin_level=2];area["ISO3166-1"="LU"][admin_level=2];)->.a;"""

    const val CAMERA_QUERY = """[out:json][timeout:180];$AREA node["highway"="speed_camera"](area.a);out;"""

    const val SECTION_QUERY =
        """[out:json][timeout:180];$AREA rel["enforcement"="average_speed"](area.a)->.r;.r out body;""" +
            """(node(r.r:"from");node(r.r:"to"););out;"""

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
                kind = "vast",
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
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build()

    private fun query(q: String): String {
        val request =
            HttpRequest
                .newBuilder(URI(overpassUrl))
                .header("User-Agent", "Ritmo/0.1 (navigation server)")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(Duration.ofMinutes(4))
                .POST(HttpRequest.BodyPublishers.ofString("data=" + URLEncoder.encode(q, Charsets.UTF_8)))
                .build()
        // Overpass is often busy; it asks clients to back off exponentially.
        var wait = 15_000L
        repeat(RETRIES) { attempt ->
            val response = http.send(request, HttpResponse.BodyHandlers.ofString())
            when {
                response.statusCode() == 200 -> return response.body()
                response.statusCode() in BUSY && attempt < RETRIES - 1 -> {
                    Thread.sleep(wait)
                    wait *= 2
                }
                else -> throw IllegalStateException("Overpass: ${response.statusCode()}")
            }
        }
        throw IllegalStateException("Overpass: no answer")
    }

    fun refresh() {
        val cameras = OsmCameras.parseCameras(query(OsmCameras.CAMERA_QUERY))
        // Overpass asks clients to space their queries.
        Thread.sleep(10_000)
        val sections = OsmCameras.parseSections(query(OsmCameras.SECTION_QUERY))
        // Keep the last good set when a download comes back (nearly) empty.
        if (cameras.size < 100) throw IllegalStateException("Too few cameras from Overpass: ${cameras.size}")
        val fixed = OsmCameras.tidy(cameras, sections)
        store.replaceCameras(OsmCameras.SOURCE, fixed + sections)
        log.info("OSM: {} fixed cameras ({} nodes), {} average speed sections", fixed.size, cameras.size, sections.size)
    }

    private companion object {
        const val RETRIES = 4
        val BUSY = setOf(429, 502, 503, 504)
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
