package app.brumi.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class WarningPrefsTest {
    @Test
    fun `defaults speak serious warnings and enforcement, others a tone, all on the map`() {
        val prefs = WarningPrefs()
        assertEquals(WarningPref(true, WarningSound.SPOKEN), prefs[ReportType.SPEED_CAMERA])
        assertEquals(WarningPref(true, WarningSound.SPOKEN), prefs[ReportType.ROADWORK])
        assertEquals(WarningPref(true, WarningSound.TONE), prefs[ReportType.BAD_ROAD])
    }

    @Test
    fun `choices survive encoding`() {
        val prefs =
            WarningPrefs()
                .with(ReportType.POLICE, WarningPref(false, WarningSound.NONE))
                .with(ReportType.TRAFFIC_JAM, WarningPref(true, WarningSound.TONE))
        assertEquals(prefs, WarningPrefs.decode(prefs.encode()))
        assertEquals(WarningPrefs(), WarningPrefs.decode("onzin,flitser=x"))
    }
}
