package app.brumi.core.navigation

import app.brumi.core.model.Hazard
import app.brumi.core.model.ReportType
import app.brumi.core.model.SectionCheck
import app.brumi.core.model.WarningPrefs
import app.brumi.core.model.WarningSound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HazardAlertsTest {
    private fun camera(subtype: String? = "Vast", limit: Int? = 80) =
        Hazard(ReportType.SPEED_CAMERA, "Flitser", 900, subtype = subtype, limitKmh = limit)

    private fun alertFor(
        hazard: Hazard,
        speed: Int = 78,
        roadLimit: Int? = 80,
        speakAll: Boolean = true,
        choice: WarningSound = WarningPrefs()[hazard.type].sound,
    ) = HazardAlerts.alert(hazard, speed, roadLimit, marginKmh = 2, speakAll = speakAll, choice = choice)!!

    @Test
    fun `the driver's choice per kind`() {
        assertNull(HazardAlerts.alert(camera(), 78, 80, 2, speakAll = true, choice = WarningSound.NONE))
        assertEquals(Alert(AlertSound.CAMERA), alertFor(camera(), choice = WarningSound.TONE))
        val badRoad = Hazard(ReportType.BAD_ROAD, "Slecht wegdek", 400)
        assertEquals(Alert(AlertSound.NOTICE), alertFor(badRoad))
        assertEquals("Let op: slecht wegdek over 400 m", alertFor(badRoad, choice = WarningSound.SPOKEN).speech)
    }

    @Test
    fun `speed camera with its limit`() {
        val a = alertFor(camera())
        assertEquals(AlertSound.CAMERA, a.sound)
        assertEquals("Flitser, maximum snelheid 80 kilometer per uur", a.speech)
    }

    @Test
    fun `red light and speed camera`() {
        assertEquals(
            "Flitser, rood licht en snelheid. Maximum snelheid 80 kilometer per uur",
            alertFor(camera("Rood licht en snelheid")).speech,
        )
        assertEquals("Flitser, rood licht", alertFor(camera("Rood licht", null), roadLimit = 50).speech)
    }

    @Test
    fun `too fast is said with the warning`() {
        assertEquals(
            "Flitser, maximum snelheid 80 kilometer per uur. Je rijdt te hard.",
            alertFor(camera(), speed = 91).speech,
        )
    }

    @Test
    fun `no spoken speeding remark at an average speed check`() {
        val a = alertFor(Hazard(ReportType.AVERAGE_SPEED_CHECK, "Trajectcontrole", 1_500, limitKmh = 100), speed = 120)
        assertEquals("Trajectcontrole, maximum snelheid 100 kilometer per uur", a.speech)
    }

    @Test
    fun `camera without own limit uses the road limit, and is spoken with voice off`() {
        val a = alertFor(camera(limit = null), roadLimit = 100, speakAll = false)
        assertEquals("Flitser, maximum snelheid 100 kilometer per uur", a.speech)
    }

    @Test
    fun `average speed check`() {
        val a = alertFor(Hazard(ReportType.AVERAGE_SPEED_CHECK, "Trajectcontrole", 1_500, limitKmh = 100))
        assertEquals(AlertSound.SECTION, a.sound)
        assertEquals("Trajectcontrole, maximum snelheid 100 kilometer per uur", a.speech)
    }

    @Test
    fun `serious hazards are spoken, others only sound`() {
        val accident = alertFor(Hazard(ReportType.ACCIDENT, "Ongeluk", 500))
        assertEquals(AlertSound.ACCIDENT, accident.sound)
        assertEquals("Let op: ongeluk over 500 m", accident.speech)
        val work = alertFor(Hazard(ReportType.ROADWORK, "Werk", 500))
        assertEquals(AlertSound.ROADWORK, work.sound)
        assertEquals("Let op: werkzaamheden over 500 m", work.speech)
        assertNull(alertFor(Hazard(ReportType.ACCIDENT, "Ongeluk", 500), speakAll = false).speech)
    }

    @Test
    fun `each hazard once, and a tone when the section average goes over`() {
        val alerts = HazardAlerts()
        val hazard = camera()

        fun next(
            id: String?,
            average: Int?,
        ) = alerts.next(
            id,
            hazard.takeIf { id != null },
            SectionCheck(5_000, 100, average, 3_000),
            speedKmh = 100,
            roadLimitKmh = 100,
            marginKmh = 2,
            speakAll = true,
            sectionTone = true,
        )
        assertEquals(1, next("a", 98).size)
        assertEquals(0, next("a", 99).size)
        assertEquals(listOf(Alert(AlertSound.SECTION_OVER)), next(null, 104))
        assertEquals(0, next(null, 105).size)
        assertEquals(0, next(null, 100).size)
        assertEquals(listOf(Alert(AlertSound.SECTION_OVER)), next(null, 103))
    }

    @Test
    fun `the end of a section closes with a tone, the average and a summary`() {
        val alerts = HazardAlerts()

        fun next(
            section: SectionCheck?,
            sound: WarningSound = WarningSound.SPOKEN,
        ) = alerts.next(
            null,
            null,
            section,
            speedKmh = 100,
            roadLimitKmh = 100,
            marginKmh = 2,
            speakAll = true,
            sectionTone = true,
            warnings =
                WarningPrefs().with(
                    ReportType.AVERAGE_SPEED_CHECK,
                    WarningPrefs()[ReportType.AVERAGE_SPEED_CHECK].copy(sound = sound),
                ),
        )
        next(SectionCheck(4_200, 100, 97, 2_000))
        next(SectionCheck(4_200, 100, 97, 40))
        val end = next(null)
        assertEquals(
            listOf(Alert(AlertSound.SECTION_END, "Einde trajectcontrole. Je reed gemiddeld 97 kilometer per uur.")),
            end,
        )
        assertEquals(
            "Einde trajectcontrole · gemiddeld 97 km/u (max 100)",
            alerts.finished?.let(HazardAlerts::sectionSummary),
        )
        // Only once.
        assertEquals(0, next(null).size)
        assertNull(alerts.finished)
        // Turned off halfway: no end.
        next(SectionCheck(4_200, 100, 97, 2_000))
        assertEquals(0, next(null).size)
        // A tone only when no speech was chosen.
        next(SectionCheck(4_200, 100, 97, 40), WarningSound.TONE)
        assertEquals(listOf(Alert(AlertSound.SECTION_END)), next(null, WarningSound.TONE))
    }
}
