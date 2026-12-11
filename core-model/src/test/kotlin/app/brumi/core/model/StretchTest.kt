package app.brumi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StretchTest {
    private val line = listOf(GeoPoint(52.0, 5.0), GeoPoint(52.0, 5.05), GeoPoint(52.0, 5.1))

    private fun length(points: List<GeoPoint>) = points.zipWithNext { a, b -> a.distanceTo(b) }.sum()

    @Test
    fun `a part of a line is cut at both ends, over a bend point`() {
        val part = line.between(2_000.0, 5_000.0)
        assertEquals(3_000.0, length(part), 1.0)
        assertEquals(2_000.0, line.first().distanceTo(part.first()), 1.0)
        // The middle point of the line lies inside the part and is kept.
        assertEquals(3, part.size)
    }

    @Test
    fun `too short or off the line, there is no stretch`() {
        assertNull(stretchAlong(line, 1_000.0, 20.0, ReportType.ROADWORK))
        assertNull(stretchAlong(emptyList(), 1_000.0, 500.0, ReportType.ROADWORK))
        assertEquals(500.0, length(stretchAlong(line, 1_000.0, 500.0, ReportType.ROAD_CLOSED)!!.points), 1.0)
    }
}
