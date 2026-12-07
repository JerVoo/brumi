package com.ritmo.core.model

import java.time.LocalDateTime

/**
 * A speed limit that holds only at certain times (OSM `maxspeed:conditional`): [kmh] (null: no limit) on the
 * days in [days] (bit 0 = Monday … bit 6 = Sunday) from minute [from] to minute [to] of the day. A window
 * past midnight (`to <= from`) belongs to the day it starts on.
 */
data class TimedLimit(val kmh: Int?, val days: Int, val from: Int, val to: Int) {
    fun appliesAt(time: LocalDateTime): Boolean {
        val minute = time.hour * 60 + time.minute
        val today = time.dayOfWeek.value - 1
        val yesterday = (today + 6) % 7
        return if (from < to) {
            on(today) && minute >= from && minute < to
        } else {
            (on(today) && minute >= from) || (on(yesterday) && minute < to)
        }
    }

    private fun on(day: Int) = days and (1 shl day) != 0
}
