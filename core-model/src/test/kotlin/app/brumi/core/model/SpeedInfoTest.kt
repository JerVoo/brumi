package app.brumi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedInfoTest {
    @Test
    fun `one step towards danger per km per hour over, fully danger past the margin`() {
        fun share(kmh: Int) = SpeedInfo(limitKmh = 50, currentKmh = kmh, marginKmh = 2).overShare
        assertEquals(0f, share(50), 0.001f)
        assertEquals(1f / 3, share(51), 0.001f)
        assertEquals(2f / 3, share(52), 0.001f)
        assertEquals(1f, share(53), 0.001f)
        assertFalse(SpeedInfo(50, 52, 2).isOverLimit)
        assertTrue(SpeedInfo(50, 53, 2).isOverLimit)
        assertEquals(0f, SpeedInfo(null, 130).overShare, 0.001f)
    }
}
