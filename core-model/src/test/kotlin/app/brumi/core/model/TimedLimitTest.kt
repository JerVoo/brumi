package app.brumi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TimedLimitTest {
    private val night = TimedLimit(130, 0b1111111, 19 * 60, 6 * 60)

    // 2026-12-07 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, 7 + day, hour, minute)

    @Test
    fun `night window crosses midnight`() {
        assertFalse(night.appliesAt(at(0, 18, 59)))
        assertTrue(night.appliesAt(at(0, 19)))
        assertTrue(night.appliesAt(at(1, 5, 59)))
        assertFalse(night.appliesAt(at(1, 6)))
    }

    @Test
    fun `weekday window belongs to the day it starts`() {
        val school = TimedLimit(30, 0b0011111, 7 * 60, 17 * 60)
        assertTrue(school.appliesAt(at(4, 8)))
        assertFalse(school.appliesAt(at(5, 8)))
        val fridayNight = TimedLimit(80, 0b0010000, 22 * 60, 6 * 60)
        assertTrue(fridayNight.appliesAt(at(5, 2)))
        assertFalse(fridayNight.appliesAt(at(4, 2)))
    }

    @Test
    fun `profile uses the timed limit while it applies`() {
        val profile =
            SpeedProfile(doubleArrayOf(0.0, 1000.0), listOf(100, 100), listOf(listOf(night), emptyList()))
        assertEquals(100, profile.limitAt(500.0, at(0, 12)))
        assertEquals(130, profile.limitAt(500.0, at(0, 21)))
        assertEquals(1000.0 to 100, profile.nextChange(500.0, 2000.0, at(0, 21)))
        assertEquals(null, profile.nextChange(500.0, 2000.0, at(0, 12)))
    }
}
