package app.brumi.core.data

import app.brumi.core.data.routing.RoutePlanner
import app.brumi.core.data.routing.RoutePreference
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Place
import app.brumi.core.model.Route
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutePlannerTest {
    private val place = Place("Werk", "", GeoPoint(52.0, 5.0))

    private fun route(
        km: Double,
        min: Double,
    ) = Route(emptyList(), emptyList(), km * 1_000, min * 60, place)

    @Test
    fun `always fastest, shortest and eco, then the motorway-free route and one alternative`() {
        val choices =
            RoutePlanner.combine(
                routes = listOf(route(21.0, 18.0), route(21.1, 18.5), route(24.0, 22.0), route(26.0, 25.0)),
                noMotorway = route(17.0, 27.0),
                shortest = route(16.0, 29.0),
                eco = route(20.0, 21.0),
                tourist = route(23.0, 30.0),
            )
        assertEquals(
            listOf("Snelste", "Kortste", "Eco", "Toeristisch", "Zonder snelweg", "Alternatief"),
            choices.map { it.label },
        )
        assertEquals(listOf(21.0, 16.0, 20.0, 23.0, 17.0, 24.0), choices.map { it.route.lengthMeters / 1_000 })
    }

    @Test
    fun `the same route is one choice, extras only when they differ`() {
        val choices = RoutePlanner.combine(listOf(route(5.0, 12.0)), noMotorway = route(5.05, 12.0))
        assertEquals(listOf("Snelste · kortste · eco · toeristisch"), choices.map { it.label })
        assertEquals(RoutePreference.entries.toSet() - RoutePreference.CURVY, choices.single().preferences)
    }

    @Test
    fun `only the standard routes that coincide are merged`() {
        val choices =
            RoutePlanner.combine(
                listOf(route(21.0, 18.0)),
                noMotorway = null,
                shortest = route(16.0, 29.0),
                eco = route(21.0, 18.0),
                tourist = route(25.0, 30.0),
            )
        assertEquals(listOf("Snelste · eco", "Kortste", "Toeristisch"), choices.map { it.label })
    }

    @Test
    fun `a curvy route only when GraphHopper gave one`() {
        val curvy = RoutePlanner.combine(listOf(route(21.0, 18.0)), noMotorway = null, curvy = route(34.0, 41.0))
        assertEquals(listOf("Snelste · kortste · eco · toeristisch", "Bochtig"), curvy.map { it.label })
        val none = RoutePlanner.combine(listOf(route(21.0, 18.0)), noMotorway = null)
        assertEquals(listOf("Snelste · kortste · eco · toeristisch"), none.map { it.label })
    }
}
