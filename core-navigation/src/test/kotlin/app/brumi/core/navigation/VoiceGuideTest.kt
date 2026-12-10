package app.brumi.core.navigation

import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Maneuver
import app.brumi.core.model.Place
import app.brumi.core.model.Route
import app.brumi.core.model.RouteManeuver
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceGuideTest {
    // 1.5 km north, right turn, 120 m east, left turn, 400 m north to the destination.
    private val mPerLat = 111_195.0
    private val a = GeoPoint(52.0, 5.0)
    private val b = GeoPoint(52.0 + 1_500 / mPerLat, 5.0)
    private val c = GeoPoint(b.lat, 5.0 + 120 / (mPerLat * Math.cos(Math.toRadians(b.lat))))
    private val d = GeoPoint(c.lat + 400 / mPerLat, c.lon)
    private val route =
        Route(
            points = listOf(a, b, c, d),
            maneuvers =
                listOf(
                    RouteManeuver(Maneuver.STRAIGHT, 0, "Stationsweg", lengthMeters = 1_500.0, durationSeconds = 108.0),
                    RouteManeuver(Maneuver.RIGHT, 1, "Domstraat", lengthMeters = 120.0, durationSeconds = 20.0),
                    RouteManeuver(Maneuver.LEFT, 2, "Oudegracht", lengthMeters = 400.0, durationSeconds = 50.0),
                    RouteManeuver(Maneuver.ARRIVE, 3, ""),
                ),
            lengthMeters = 2_020.0,
            durationSeconds = 178.0,
            destination = Place("Werk", "", d),
        )

    @Test
    fun `a drive along the route gets a sensible series of prompts`() {
        val engine = NavigationEngine(route)
        val guide = VoiceGuide(route)
        val fixes = runBlocking { RouteSimulator(route, speedUp = 1.0, tickMillis = 0).fixes().toList() }
        val prompts = fixes.mapNotNull { guide.next(engine.update(it)) }
        assertEquals(
            listOf(
                "Volg de route. Over 1,5 kilometer, sla rechtsaf naar Domstraat.",
                "Over 190 meter, sla rechtsaf naar Domstraat, en daarna sla linksaf naar Oudegracht.",
                "Sla nu rechtsaf naar Domstraat, en daarna sla linksaf naar Oudegracht.",
                "Sla nu linksaf naar Oudegracht.",
                "Over 200 meter, bereik je je bestemming.",
                "Je bestemming ligt voor je.",
                "Je hebt je bestemming bereikt.",
            ),
            prompts,
        )
    }

    @Test
    fun `on the motorway prompts come at 5 km, 2 km, 1 km and 300 m`() {
        val start = GeoPoint(52.0, 5.0)
        val exit = GeoPoint(52.0 + 8_000 / mPerLat, 5.0)
        val end = GeoPoint(exit.lat, 5.0 + 500 / (mPerLat * Math.cos(Math.toRadians(exit.lat))))
        val motorway =
            Route(
                points = listOf(start, exit, end),
                maneuvers =
                    listOf(
                        RouteManeuver(
                            Maneuver.STRAIGHT,
                            0,
                            "A28",
                            lengthMeters = 8_000.0,
                            durationSeconds = 288.0,
                            onMotorway = true,
                        ),
                        RouteManeuver(
                            Maneuver.EXIT_RIGHT,
                            1,
                            "Afrit 37",
                            "Groningen",
                            exitNumber = "37",
                            lengthMeters = 500.0,
                        ),
                        RouteManeuver(Maneuver.ARRIVE, 2, ""),
                    ),
                lengthMeters = 8_500.0,
                durationSeconds = 330.0,
                destination = Place("Werk", "", end),
            )
        val engine = NavigationEngine(motorway)
        val guide = VoiceGuide(motorway)
        val prompts =
            SAMPLES.mapNotNull { along ->
                guide.next(engine.update(LocationFix(GeoPoint(start.lat + along / mPerLat, 5.0), 30.0)))
            }
        assertEquals(
            listOf(
                "Volg de route. Over 8 kilometer, neem afrit 37 richting Groningen.",
                "Over 5 kilometer, neem afrit 37 richting Groningen.",
                "Over 2 kilometer, neem afrit 37 richting Groningen.",
                "Over 1 kilometer, neem afrit 37 richting Groningen.",
                "Over 300 meter, neem afrit 37 richting Groningen.",
            ),
            prompts,
        )
    }

    @Test
    fun `the overview lists the turns still ahead`() {
        val engine = NavigationEngine(route)
        val ahead = engine.upcoming(alongMeters = 1_000.0)
        assertEquals(listOf(Maneuver.RIGHT, Maneuver.LEFT, Maneuver.ARRIVE), ahead.map { it.maneuver.maneuver })
        assertEquals(500.0, ahead.first().distanceMeters, 2.0)
        assertEquals(listOf(Maneuver.ARRIVE), engine.upcoming(alongMeters = 1_700.0).map { it.maneuver.maneuver })
    }

    @Test
    fun `distances are spoken in rounded Dutch units`() {
        assertEquals("80 meter", VoiceGuide.distance(83.0))
        assertEquals("1 kilometer", VoiceGuide.distance(1_020.0))
        assertEquals("2,4 kilometer", VoiceGuide.distance(2_380.0))
    }

    @Test
    fun `onto the motorway by its on-ramp`() {
        assertEquals(
            "sla rechtsaf de A28 richting Assen / Groningen op",
            VoiceGuide.action(
                RouteManeuver(Maneuver.RIGHT, 0, "A28", "Assen / Groningen", entersMotorway = true),
            ),
        )
        assertEquals(
            "rijd de A7 op",
            VoiceGuide.action(RouteManeuver(Maneuver.STRAIGHT, 0, "A7", entersMotorway = true)),
        )
        assertEquals(
            "neem de oprit links richting Zwolle",
            VoiceGuide.action(RouteManeuver(Maneuver.LEFT, 0, "", "Zwolle", entersMotorway = true)),
        )
    }

    @Test
    fun `exits and roundabouts`() {
        assertEquals(
            "neem afrit 12 richting Utrecht",
            VoiceGuide.action(RouteManeuver(Maneuver.EXIT_RIGHT, 0, "Afrit 12", "Utrecht", exitNumber = "12")),
        )
        assertEquals(
            "neem op de rotonde de tweede afslag",
            VoiceGuide.action(RouteManeuver(Maneuver.ROUNDABOUT, 0, "", roundaboutExit = 2)),
        )
        assertEquals(
            "neem op de rotonde de eerste afslag naar Schutstraat",
            VoiceGuide.action(RouteManeuver(Maneuver.ROUNDABOUT, 0, "Schutstraat", roundaboutExit = 1)),
        )
    }

    private companion object {
        /** Metres along the motorway route: just before and just past each mark. */
        val SAMPLES = listOf(0.0, 2_900.0, 3_010.0, 3_200.0, 6_010.0, 6_200.0, 7_010.0, 7_200.0, 7_710.0, 7_800.0)
    }
}
