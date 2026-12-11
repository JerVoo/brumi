package app.brumi.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SoundModeTest {
    @Test
    fun `the button steps from off through every level and back to off`() {
        val seen = generateSequence(SoundMode.OFF) { it.next() }.take(6).toList()
        assertEquals(
            listOf(
                SoundMode.OFF,
                SoundMode.ALERTS,
                SoundMode.SHORT,
                SoundMode.NORMAL,
                SoundMode.FULL,
                SoundMode.OFF,
            ),
            seen,
        )
    }

    @Test
    fun `the mode follows the settings`() {
        assertEquals(SoundMode.OFF, SoundMode.of(false, VoiceDetail.FULL))
        assertEquals(SoundMode.NORMAL, SoundMode.of(true, VoiceDetail.NORMAL))
        assertEquals(SoundMode.ALERTS, SoundMode.of(true, VoiceDetail.ALERTS))
    }
}
