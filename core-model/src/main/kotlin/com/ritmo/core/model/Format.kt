package com.ritmo.core.model

import kotlin.math.roundToInt

/** Dutch display formatting for distances and durations. */
object Format {
    /** 40 m, 600 m, 1,2 km, 14 km. Rounds like navigation apps do: 10 m steps below 1 km. */
    fun distance(meters: Int): String =
        when {
            meters < 1000 -> "${(meters / 10.0).roundToInt() * 10} m"
            meters < 10_000 -> {
                val tenths = (meters / 100.0).roundToInt()
                "${tenths / 10},${tenths % 10} km"
            }
            else -> "${(meters / 1000.0).roundToInt()} km"
        }

    fun minutes(minutes: Int): String = if (minutes < 60) "$minutes min" else "${minutes / 60} u ${minutes % 60} min"
}
