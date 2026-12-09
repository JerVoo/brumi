package app.brumi.core.navigation

import app.brumi.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixFilterTest {
    private val start = GeoPoint(52.0894, 5.1101)

    /** A point [meters] north of the start. */
    private fun north(meters: Double) = GeoPoint(start.lat + meters / 111_320.0, start.lon)

    private fun fix(meters: Double, second: Int, accuracy: Double?, speed: Double = 14.0) =
        LocationFix(north(meters), speed, accuracyMeters = accuracy, timeMillis = second * 1_000L)

    @Test
    fun `keeps a normal drive`() {
        val filter = FixFilter()
        val kept = (0..20).count { filter.accept(fix(it * 14.0, it, accuracy = 5.0)) }
        assertEquals(21, kept)
    }

    @Test
    fun `drops a network fix between gps fixes`() {
        val filter = FixFilter()
        assertTrue(filter.accept(fix(0.0, 0, 5.0)))
        assertTrue(filter.accept(fix(14.0, 1, 5.0)))
        assertFalse(filter.accept(fix(250.0, 2, 300.0)))
        assertTrue(filter.accept(fix(42.0, 3, 5.0)))
    }

    @Test
    fun `uses network fixes when gps is gone for a while`() {
        val filter = FixFilter()
        assertTrue(filter.accept(fix(0.0, 0, 5.0)))
        assertTrue(filter.accept(fix(200.0, 15, 80.0)))
    }

    @Test
    fun `drops fixes that arrive out of order`() {
        val filter = FixFilter()
        assertTrue(filter.accept(fix(28.0, 2, 5.0)))
        assertFalse(filter.accept(fix(14.0, 1, 5.0)))
    }

    @Test
    fun `drops an impossible jump but follows when it holds`() {
        val filter = FixFilter()
        assertTrue(filter.accept(fix(0.0, 0, 5.0)))
        // 2 km in one second: rejected a few times, then accepted (for example after a tunnel).
        assertFalse(filter.accept(fix(2_000.0, 1, 5.0)))
        assertFalse(filter.accept(fix(2_014.0, 2, 5.0)))
        assertFalse(filter.accept(fix(2_028.0, 3, 5.0)))
        assertTrue(filter.accept(fix(2_042.0, 4, 5.0)))
        assertTrue(filter.accept(fix(2_056.0, 5, 5.0)))
    }

    @Test
    fun `takes fixes without time or accuracy`() {
        val filter = FixFilter()
        assertTrue(filter.accept(LocationFix(start, 0.0)))
        assertTrue(filter.accept(LocationFix(north(5_000.0), 0.0)))
    }
}
