package com.ritmo.server.limits

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ConditionalLimitsTest {
    @Test
    fun `dutch motorway at night`() {
        assertEquals(listOf(TimedLimit(130, 0b1111111, 19 * 60, 6 * 60)), ConditionalLimits.parse("130 @ (19:00-06:00)"))
    }

    @Test
    fun `school zone on weekdays with two windows`() {
        assertEquals(
            listOf(TimedLimit(30, 0b0011111, 7 * 60, 9 * 60), TimedLimit(30, 0b0011111, 16 * 60, 18 * 60)),
            ConditionalLimits.parse("30 @ (Mo-Fr 07:00-09:00,16:00-18:00)"),
        )
    }

    @Test
    fun `several parts, weather left out, no limit kept`() {
        assertEquals(
            listOf(TimedLimit(null, 0b1100000, 0, 1440), TimedLimit(120, 0b1111111, 22 * 60, 6 * 60)),
            ConditionalLimits.parse("none @ (Sa,Su); 80 @ wet; 120 @ (22:00-06:00)"),
        )
        assertEquals(listOf(TimedLimit(60, 0b1110001, 0, 1440)), ConditionalLimits.parse("60 @ (Fr-Mo)"))
    }

    @Test
    fun `unreadable conditions give nothing`() {
        assertNull(ConditionalLimits.parse("80 @ wet"))
        assertNull(ConditionalLimits.parse("60 @ (weight>7.5)"))
        assertEquals(listOf(TimedLimit(50, 0b0011111, 420, 1140)), ConditionalLimits.parse("50 @ (Mo-Fr 07:00-19:00; PH off)"))
        assertNull(ConditionalLimits.parse("30 @ (Jan-Mar 07:00-09:00)"))
    }

    @Test
    fun `csv groups ways with the same rules`() {
        val groups = ConditionalLimits.parseCsv("1|130 @ (19:00-06:00)\n2|130 @ (19:00-06:00)\n3|80 @ wet\nx|bad\n4|30 @ (Mo-Fr 08:00-17:00)")
        assertEquals(listOf(listOf(1L, 2L), listOf(4L)), groups.map { it.ways })
    }
}
