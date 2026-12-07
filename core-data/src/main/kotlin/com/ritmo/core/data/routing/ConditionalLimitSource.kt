package com.ritmo.core.data.routing

import com.ritmo.core.data.network.JsonHttp
import com.ritmo.core.model.TimedLimit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Time-dependent speed limits by OSM way id. */
interface ConditionalLimitSource {
    suspend fun table(): Map<Long, List<TimedLimit>>
}

/**
 * The table from the Ritmo server (`/v1/limits/conditional`): the same for every user, so no route leaves the
 * phone for it. Kept in memory and fetched again after [maxAgeMillis].
 */
class RitmoConditionalLimits(
    private val ritmoUrl: String,
    private val http: JsonHttp,
    private val maxAgeMillis: Long = 12 * 60 * 60 * 1000L,
    private val clock: () -> Long = System::currentTimeMillis,
) : ConditionalLimitSource {
    private val lock = Mutex()
    private var cached: Map<Long, List<TimedLimit>>? = null
    private var fetchedAt = 0L

    override suspend fun table(): Map<Long, List<TimedLimit>> =
        lock.withLock {
            val now = clock()
            cached?.takeIf { now - fetchedAt < maxAgeMillis }?.let { return it }
            val fresh = parse(http.get("${ritmoUrl.trimEnd('/')}/v1/limits/conditional"))
            cached = fresh
            fetchedAt = now
            fresh
        }

    companion object {
        internal fun parse(json: JsonElement): Map<Long, List<TimedLimit>> {
            val table = HashMap<Long, List<TimedLimit>>()
            json.jsonObject["groups"]?.jsonArray?.forEach { g ->
                val rules =
                    g.jsonObject["rules"]
                        ?.jsonArray
                        ?.mapNotNull { r ->
                            val o = r.jsonObject
                            TimedLimit(
                                // Without "kmh": no limit (German "none").
                                kmh = o["kmh"]?.jsonPrimitive?.intOrNull,
                                days = o["days"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                                from = o["from"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                                to = o["to"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                            )
                        }.orEmpty()
                if (rules.isEmpty()) return@forEach
                g.jsonObject["ways"]?.jsonArray?.forEach { w -> w.jsonPrimitive.longOrNull?.let { table[it] = rules } }
            }
            return table
        }
    }
}
