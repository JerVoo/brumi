package app.brumi.trip

import app.brumi.core.navigation.AlertSound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertTonesTest {
    @Test
    fun `every warning has its own short sound`() {
        val sounds = AlertSound.entries.map { AlertTones.samples(it).toList() }
        assertEquals("all different", sounds.size, sounds.toSet().size)
        AlertSound.entries.forEach {
            assertTrue("$it is short", AlertTones.millis(it) in 100..1_000)
            assertEquals(AlertTones.millis(it) * AlertTones.SAMPLE_RATE / 1000, AlertTones.samples(it).size.toLong())
        }
    }
}
