package app.brumi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class UntilLabelTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val now = ZonedDateTime.of(2026, 12, 10, 9, 0, 0, 0, zone) // a Thursday

    private fun at(day: Int, hour: Int, month: Int = 12) =
        ZonedDateTime.of(2026, month, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun label(end: Long?) = untilLabel(end, now.toInstant().toEpochMilli(), zone)

    @Test
    fun `today, tomorrow, this week and later`() {
        assertEquals("tot 18:00", label(at(10, 18)))
        assertEquals("tot morgen 06:00", label(at(11, 6)))
        assertEquals("tot ma 05:00", label(at(14, 5)))
        assertEquals("tot 24 dec", label(at(24, 5)))
    }

    @Test
    fun `no end, a past end or a placeholder far away gives nothing`() {
        assertNull(label(null))
        assertNull(label(at(9, 5)))
        assertNull(label(now.toInstant().toEpochMilli() + 400L * 86_400_000))
    }
}
