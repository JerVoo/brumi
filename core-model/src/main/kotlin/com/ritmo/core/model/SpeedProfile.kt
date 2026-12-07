package com.ritmo.core.model

/**
 * Speed limits along a route: limit [limits] applies from [startsMeters] (distance along the route) up to the
 * next start. A null limit means unknown or no limit; then no sign is shown.
 */
class SpeedProfile(
    private val startsMeters: DoubleArray,
    private val limits: List<Int?>,
) {
    init {
        require(startsMeters.size == limits.size)
    }

    fun limitAt(meters: Double): Int? {
        if (startsMeters.isEmpty()) return null
        var lo = 0
        var hi = startsMeters.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (startsMeters[mid] <= meters) lo = mid else hi = mid - 1
        }
        return limits[lo]
    }
}
