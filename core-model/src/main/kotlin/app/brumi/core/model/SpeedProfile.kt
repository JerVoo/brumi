package app.brumi.core.model

import java.time.LocalDateTime

/**
 * Speed limits along a route: limit [limits] applies from [startsMeters] (distance along the route) up to the
 * next start. A null limit means unknown or no limit; then no sign is shown. [conditional] holds, per section,
 * the time-dependent limits that replace the plain one while they apply (empty: none).
 */
class SpeedProfile(
    private val startsMeters: DoubleArray,
    private val limits: List<Int?>,
    private val conditional: List<List<TimedLimit>> = emptyList(),
    /**
     * Where the route drives onto the destination's parking lot (metres along it), when it ends on one:
     * entering the lot counts as arriving.
     */
    val parkingFromMeters: Double? = null,
) {
    init {
        require(startsMeters.size == limits.size)
        require(conditional.isEmpty() || conditional.size == limits.size)
    }

    fun limitAt(
        meters: Double,
        time: LocalDateTime = LocalDateTime.now(),
    ): Int? {
        if (startsMeters.isEmpty()) return null
        var lo = 0
        var hi = startsMeters.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (startsMeters[mid] <= meters) lo = mid else hi = mid - 1
        }
        return limitOf(lo, time)
    }

    /** The first change to another known limit after [meters] and no further than [within]: where, and to what. */
    fun nextChange(
        meters: Double,
        within: Double,
        time: LocalDateTime = LocalDateTime.now(),
    ): Pair<Double, Int>? {
        val now = limitAt(meters, time)
        for (i in startsMeters.indices) {
            val at = startsMeters[i]
            if (at <= meters) continue
            if (at > meters + within) return null
            val limit = limitOf(i, time) ?: continue
            if (limit != now) return at to limit
        }
        return null
    }

    private fun limitOf(
        i: Int,
        time: LocalDateTime,
    ): Int? {
        val timed = conditional.getOrNull(i)?.firstOrNull { it.appliesAt(time) } ?: return limits[i]
        return timed.kmh
    }
}
