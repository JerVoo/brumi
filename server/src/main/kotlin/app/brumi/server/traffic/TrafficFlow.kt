package app.brumi.server.traffic

import app.brumi.server.LatLon
import app.brumi.server.RouteLine
import app.brumi.server.headingDifference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

/**
 * Measurement sites in driving order: for each motorway site the next one on the same road and carriageway.
 * The stretch between two sites gets the colour of the speed measured there, as traffic maps do.
 */
object FlowLinks {
    private const val MIN_M = 100.0
    private const val MAX_M = 2_500.0
    private const val SAME_WAY_DEG = 40.0

    fun build(sites: Map<String, MeasurementSite>): Map<String, String> {
        val out = HashMap<String, String>()
        sites.values
            .filter { it.road?.startsWith("A") == true && it.heading != null }
            .groupBy { it.road }
            .values
            .forEach { road ->
                for (s in road) {
                    val heading = s.heading ?: continue
                    road
                        .asSequence()
                        .filter { it.id != s.id && it.heading != null }
                        .map { it to s.position.distanceTo(it.position) }
                        .filter { (o, d) ->
                            d in MIN_M..MAX_M &&
                                headingDifference(heading, o.heading!!) < SAME_WAY_DEG &&
                                headingDifference(heading, s.position.bearingTo(o.position)) < SAME_WAY_DEG
                        }.minByOrNull { it.second }
                        ?.let { out[s.id] = it.first.id }
                }
            }
        return out
    }
}

/**
 * The road between two sites as a line on the map. At first a straight line; in the background the routing
 * server is asked once for the real road (with the heading, so it keeps to the right carriageway), and that
 * shape is remembered. A detour much longer than the straight line is not trusted.
 */
class SegmentShapes(
    private val routingUrl: String?,
) {
    private val log = LoggerFactory.getLogger(SegmentShapes::class.java)
    private val cache = ConcurrentHashMap<String, List<LatLon>>()
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val queue = Channel<Pair<MeasurementSite, MeasurementSite>>(capacity = QUEUE)
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    /** The road from [a] to [b], or null while it is not known yet (it is then asked for). */
    fun shape(a: MeasurementSite, b: MeasurementSite): List<LatLon>? {
        val key = "${a.id}>${b.id}"
        cache[key]?.let { return it }
        if (routingUrl != null && asked.add(key)) queue.trySend(a to b)
        return known[key]
    }

    /** Shapes set directly (tests). */
    private val known = ConcurrentHashMap<String, List<LatLon>>()

    fun put(a: MeasurementSite, b: MeasurementSite, line: List<LatLon>) {
        known["${a.id}>${b.id}"] = line
    }

    /** Asks the routing server for one shape at a time, gently. */
    fun start(scope: CoroutineScope) {
        if (routingUrl == null) return
        scope.launch(Dispatchers.IO) {
            for ((a, b) in queue) {
                runCatching { fetch(a, b) }
                    .onSuccess { line -> if (line != null) cache["${a.id}>${b.id}"] = line }
                    .onFailure { log.debug("Shape {}>{} failed", a.id, b.id, it) }
                delay(PAUSE_MS)
            }
        }
    }

    private fun fetch(a: MeasurementSite, b: MeasurementSite): List<LatLon>? {
        fun loc(s: MeasurementSite) =
            buildJsonObject {
                put("lat", s.position.lat)
                put("lon", s.position.lon)
                s.heading?.let {
                    put("heading", it.toInt())
                    put("heading_tolerance", 45)
                }
            }
        val body =
            buildJsonObject {
                put("locations", JsonArray(listOf(loc(a), loc(b))))
                put("costing", JsonPrimitive("auto"))
                put("directions_type", JsonPrimitive("none"))
            }.toString()
        val request =
            HttpRequest
                .newBuilder(URI("${routingUrl!!.trimEnd('/')}/route"))
                .header("Content-Type", "application/json")
                .header("User-Agent", "Brumi/0.1 (navigation server)")
                .timeout(Duration.ofSeconds(20))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) return null
        val shape =
            Json
                .parseToJsonElement(response.body())
                .jsonObject["trip"]
                ?.jsonObject
                ?.get("legs")
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("shape")
                ?.jsonPrimitive
                ?.content ?: return null
        val line = RouteLine.decode(shape, 6)
        val straight = a.position.distanceTo(b.position)
        return line.points.takeIf { line.length <= straight * 1.6 + 300 && it.size >= 2 }
    }

    private companion object {
        const val QUEUE = 5_000
        const val PAUSE_MS = 2_000L
    }
}
