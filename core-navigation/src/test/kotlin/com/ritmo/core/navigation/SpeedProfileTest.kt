package com.ritmo.core.navigation

import com.ritmo.core.model.SpeedProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedProfileTest {
    private val profile = SpeedProfile(doubleArrayOf(0.0, 500.0, 800.0, 2_000.0), listOf(100, 100, null, 80))

    @Test
    fun `next change skips equal and unknown limits`() {
        assertEquals(2_000.0 to 80, profile.nextChange(100.0, within = 2_000.0))
        assertNull(profile.nextChange(100.0, within = 1_000.0))
        assertNull(profile.nextChange(2_100.0, within = 5_000.0))
    }
}
