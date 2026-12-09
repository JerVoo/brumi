package app.brumi.core.data.routing

import app.brumi.core.data.network.JsonHttp
import app.brumi.core.data.network.ServiceException
import app.brumi.core.model.Route
import app.brumi.core.model.SpeedProfile
import app.brumi.core.model.TimedLimit
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Speed limits along a planned route (from OSM `maxspeed`). */
interface SpeedLimits {
    suspend fun along(route: Route): SpeedProfile
}

/** Asks Valhalla's trace_attributes for the limit of every road section the route uses. */
class ValhallaSpeedLimits(
    private val baseUrl: String,
    private val http: JsonHttp,
    /** Time-dependent limits by OSM way id; without them only the plain limits are used. */
    private val conditional: ConditionalLimitSource? = null,
) : SpeedLimits {
    override suspend fun along(route: Route): SpeedProfile {
        val request =
            buildJsonObject {
                put("encoded_polyline", Polyline.encode(route.points))
                put("shape_match", "edge_walk")
                put("costing", "auto")
                putJsonObject("filters") {
                    put(
                        "attributes",
                        buildJsonArray {
                            add(JsonPrimitive("edge.speed_limit"))
                            add(JsonPrimitive("edge.length"))
                            add(JsonPrimitive("edge.way_id"))
                        },
                    )
                    put("action", "include")
                }
            }
        val response = http.post("${baseUrl.trimEnd('/')}/trace_attributes", request.toString()).jsonObject
        val timed =
            try {
                conditional?.table().orEmpty()
            } catch (_: ServiceException) {
                emptyMap()
            }
        return parse(response, timed)
    }

    companion object {
        /** Above this a limit is Valhalla's "unlimited" marker (German Autobahn): no sign. */
        private const val MAX_REAL_LIMIT = 150

        internal fun parse(
            response: JsonObject,
            timed: Map<Long, List<TimedLimit>> = emptyMap(),
        ): SpeedProfile {
            val edges = response["edges"]?.jsonArray ?: throw ServiceException("Geen snelheidslimieten gevonden")
            val starts = DoubleArray(edges.size)
            val limits = ArrayList<Int?>(edges.size)
            val conditional = ArrayList<List<TimedLimit>>(edges.size)
            var at = 0.0
            edges.forEachIndexed { i, e ->
                val edge = e.jsonObject
                starts[i] = at
                limits += edge["speed_limit"]?.jsonPrimitive?.intOrNull?.takeIf { it in 1..MAX_REAL_LIMIT }
                conditional +=
                    edge["way_id"]
                        ?.jsonPrimitive
                        ?.longOrNull
                        ?.let { timed[it] }
                        .orEmpty()
                at += (edge["length"]?.jsonPrimitive?.doubleOrNull ?: 0.0) * 1_000
            }
            return SpeedProfile(starts, limits, if (conditional.any { it.isNotEmpty() }) conditional else emptyList())
        }
    }
}
