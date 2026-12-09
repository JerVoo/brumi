package app.brumi.core.theme

import app.brumi.core.model.DayNightMode
import app.brumi.core.theme.daynight.SunCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class SunCalculatorTest {
    private val utrecht = 52.09 to 5.12
    private val amsterdam = ZoneId.of("Europe/Amsterdam")

    @Test
    fun `sunrise and sunset in Utrecht at the summer solstice`() {
        val t = SunCalculator.sunTimes(LocalDate.of(2026, 6, 21), utrecht.first, utrecht.second)
        // Reference (KNMI): sunrise 05:18, sunset 22:05 local time (CEST).
        assertNear(ZonedDateTime.of(2026, 6, 21, 5, 18, 0, 0, amsterdam).toInstant(), t.sunrise!!)
        assertNear(ZonedDateTime.of(2026, 6, 21, 22, 5, 0, 0, amsterdam).toInstant(), t.sunset!!)
    }

    @Test
    fun `sunrise and sunset in Utrecht in December`() {
        val t = SunCalculator.sunTimes(LocalDate.of(2026, 12, 6), utrecht.first, utrecht.second)
        // Reference: sunrise about 08:35, sunset about 16:29 local time (CET).
        assertNear(ZonedDateTime.of(2026, 12, 6, 8, 35, 0, 0, amsterdam).toInstant(), t.sunrise!!)
        assertNear(ZonedDateTime.of(2026, 12, 6, 16, 29, 0, 0, amsterdam).toInstant(), t.sunset!!)
    }

    @Test
    fun `isSunDown is true at night and false at noon`() {
        val noon = ZonedDateTime.of(2026, 12, 6, 12, 0, 0, 0, amsterdam).toInstant()
        val evening = ZonedDateTime.of(2026, 12, 6, 22, 0, 0, 0, amsterdam).toInstant()
        val earlyMorning = ZonedDateTime.of(2026, 12, 7, 0, 30, 0, 0, amsterdam).toInstant()
        assertFalse(SunCalculator.isSunDown(noon, utrecht.first, utrecht.second))
        assertTrue(SunCalculator.isSunDown(evening, utrecht.first, utrecht.second))
        assertTrue(SunCalculator.isSunDown(earlyMorning, utrecht.first, utrecht.second))
    }

    @Test
    fun `manual modes override the sun`() {
        assertTrue(DayNightMode.NIGHT.isNight(sunIsDown = false, systemDark = false))
        assertFalse(DayNightMode.DAY.isNight(sunIsDown = true, systemDark = true))
        assertTrue(DayNightMode.SYSTEM.isNight(sunIsDown = false, systemDark = true))
        assertEquals(true, DayNightMode.SUN.isNight(sunIsDown = true, systemDark = false))
    }

    private fun assertNear(expected: Instant, actual: Instant) {
        val diff = Duration.between(expected, actual).abs()
        assertTrue("Expected $expected, got $actual (diff $diff)", diff <= Duration.ofMinutes(5))
    }
}
