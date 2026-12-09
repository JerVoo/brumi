package app.brumi.core.data

import app.brumi.core.data.routing.BrumiConditionalLimits
import app.brumi.core.data.routing.ValhallaSpeedLimits
import app.brumi.core.model.TimedLimit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class ConditionalLimitsTest {
    @Test
    fun `night limit from the server table applies on the matching ways`() {
        val table =
            BrumiConditionalLimits.parse(
                Json.parseToJsonElement(
                    """{"groups":[{"rules":[{"kmh":130,"days":127,"from":1140,"to":360}],"ways":[6928052]},
                       {"rules":[{"days":96,"from":0,"to":1440}],"ways":[42]}],"updatedAt":1}""",
                ),
            )
        assertEquals(listOf(TimedLimit(130, 127, 1140, 360)), table[6928052])
        assertEquals(listOf(TimedLimit(null, 96, 0, 1440)), table[42])

        val profile =
            ValhallaSpeedLimits.parse(
                Json
                    .parseToJsonElement(
                        """{"edges":[{"speed_limit":100,"way_id":6928052,"length":1.0},{"speed_limit":100,"way_id":7,"length":1.0}]}""",
                    ).jsonObject,
                table,
            )
        // Monday 2026-12-07.
        val noon = LocalDateTime.of(2026, 12, 7, 12, 0)
        val evening = LocalDateTime.of(2026, 12, 7, 20, 0)
        assertEquals(100, profile.limitAt(500.0, noon))
        assertEquals(130, profile.limitAt(500.0, evening))
        assertEquals(100, profile.limitAt(1500.0, evening))
    }
}
