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
            assertTrue("$it is short", AlertTones.millis(it) in 100..1_200)
            assertEquals(AlertTones.millis(it) * AlertTones.SAMPLE_RATE / 1000, AlertTones.samples(it).size.toLong())
        }
    }

    @Test
    fun `notes come in softly and the sound dies away instead of stopping`() {
        AlertSound.entries.forEach { sound ->
            val samples = AlertTones.samples(sound)
            val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }
            // The first millisecond is nearly silent: a swell, not a click.
            val first = samples.take(AlertTones.SAMPLE_RATE / 1000).maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("$sound starts softly", first < peak / 20)
            // The last sample is silent, the last 10 ms quiet.
            assertEquals(0, samples.last().toInt())
            val end = samples.takeLast(AlertTones.SAMPLE_RATE / 100).maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("$sound ends softly", end < peak / 10)
        }
    }
}
