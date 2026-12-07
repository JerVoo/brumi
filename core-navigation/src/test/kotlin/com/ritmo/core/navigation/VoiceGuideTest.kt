package com.ritmo.core.navigation

import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Maneuver
import com.ritmo.core.model.Place
import com.ritmo.core.model.Route
import com.ritmo.core.model.RouteManeuver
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
                "Volg de route. Over 1,5 kilometer, sla rechtsaf de Domstraat op.",
                "Over 190 meter, sla rechtsaf de Domstraat op, en daarna sla linksaf de Oudegracht op.",
                "Sla nu rechtsaf de Domstraat op, en daarna sla linksaf de Oudegracht op.",
                "Sla nu linksaf de Oudegracht op.",
                "Over 200 meter, bereik je je bestemming.",
                "Je bestemming ligt voor je.",
                "Je hebt je bestemming bereikt.",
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
    fun `exits and roundabouts`() {
        assertEquals(
            "neem afrit 12 richting Utrecht",
            VoiceGuide.action(RouteManeuver(Maneuver.EXIT_RIGHT, 0, "Afrit 12", "Utrecht", exitNumber = "12")),
        )
        assertEquals(
            "neem op de rotonde de tweede afslag",
            VoiceGuide.action(RouteManeuver(Maneuver.ROUNDABOUT, 0, "", exitNumber = "2")),
        )
    }
}
