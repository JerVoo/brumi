package com.ritmo.core.theme.daynight

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** Sunrise and sunset in UTC for one day, or null for polar day/night. */
data class SunTimes(val sunrise: Instant?, val sunset: Instant?)

/**
 * Sunrise and sunset after the NOAA / Almanac for Computers algorithm, accurate to a few minutes,
 * which is plenty for switching a map between day and night. Uses the "official" zenith of 90°50'
 * so the night map comes on at sunset, not at the end of twilight.
 */
object SunCalculator {
    private const val ZENITH = 90.833

    fun sunTimes(date: LocalDate, latitude: Double, longitude: Double): SunTimes =
        SunTimes(
            sunrise = event(date, latitude, longitude, rising = true),
            sunset = event(date, latitude, longitude, rising = false),
        )

    /** True when the sun is below the horizon at [instant] and the given location. */
    fun isSunDown(instant: Instant, latitude: Double, longitude: Double): Boolean {
        val date = instant.atOffset(ZoneOffset.UTC).toLocalDate()
        // Check yesterday, today and tomorrow so times around midnight UTC are handled.
        val days = listOf(date.minusDays(1), date, date.plusDays(1)).map { sunTimes(it, latitude, longitude) }
        val today = days[1]
        if (today.sunrise == null || today.sunset == null) {
            // Polar day or night: decide by whether the sun ever rises.
            return today.sunrise == null && today.sunset == null && isPolarNight(date, latitude, longitude)
        }
        val intervals =
            days.mapNotNull { t ->
                if (t.sunrise != null &&
                    t.sunset != null
                ) {
                    t.sunrise to t.sunset
                } else {
                    null
                }
            }
        return intervals.none { (rise, set) -> !instant.isBefore(rise) && instant.isBefore(set) }
    }

    private fun isPolarNight(date: LocalDate, latitude: Double, longitude: Double): Boolean {
        val n = date.dayOfYear
        val declination = 23.44 * sin(Math.toRadians(360.0 / 365.0 * (n - 81)))
        val noonAltitude = 90 - kotlin.math.abs(latitude - declination)
        return noonAltitude < 0 && longitude.isFinite()
    }

    private fun event(date: LocalDate, latitude: Double, longitude: Double, rising: Boolean): Instant? {
        val n = date.dayOfYear
        val lngHour = longitude / 15.0
        val t = if (rising) n + ((6 - lngHour) / 24) else n + ((18 - lngHour) / 24)
        val m = 0.9856 * t - 3.289
        var l = m + 1.916 * sinDeg(m) + 0.020 * sinDeg(2 * m) + 282.634
        l = normalize(l, 360.0)
        var ra = Math.toDegrees(atan(0.91764 * tanDeg(l)))
        ra = normalize(ra, 360.0)
        val lQuadrant = floor(l / 90) * 90
        val raQuadrant = floor(ra / 90) * 90
        ra = (ra + (lQuadrant - raQuadrant)) / 15
        val sinDec = 0.39782 * sinDeg(l)
        val cosDec = cos(asin(sinDec))
        val cosH = (cosDeg(ZENITH) - sinDec * sinDeg(latitude)) / (cosDec * cosDeg(latitude))
        if (cosH > 1 || cosH < -1) return null
        val h = if (rising) 360 - Math.toDegrees(acos(cosH)) else Math.toDegrees(acos(cosH))
        val localMeanTime = h / 15 + ra - 0.06571 * t - 6.622
        val utHours = normalize(localMeanTime - lngHour, 24.0)
        val seconds = (utHours * 3600).toLong()
        return date.atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds(seconds)
    }

    private fun normalize(value: Double, range: Double): Double = ((value % range) + range) % range

    private fun sinDeg(d: Double) = sin(Math.toRadians(d))

    private fun cosDeg(d: Double) = cos(Math.toRadians(d))

    private fun tanDeg(d: Double) = tan(Math.toRadians(d))
}
