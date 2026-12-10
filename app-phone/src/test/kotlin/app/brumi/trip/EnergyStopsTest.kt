package app.brumi.trip

import app.brumi.core.data.places.PlacesFeed
import app.brumi.core.data.routing.RouteOptions
import app.brumi.core.data.routing.Router
import app.brumi.core.model.Connector
import app.brumi.core.model.EnergyCandidate
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.MapPlace
import app.brumi.core.model.Place
import app.brumi.core.model.PlaceKind
import app.brumi.core.model.Route
import app.brumi.core.model.VehicleEnergy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergyStopsTest {
    private val to = Place("Eind", "", GeoPoint(52.0, 8.0))

    // Straight east along 52° N, about 205 km.
    private val route = Route((0..300).map { GeoPoint(52.0, 5.0 + it * 0.01) }, emptyList(), 205_000.0, 7_200.0, to)

    private fun charger(id: String, along: Double, kw: Int, price: Double) =
        EnergyCandidate(
            MapPlace(
                id,
                PlaceKind.CHARGING,
                GeoPoint(52.0, 5.0 + along / 68_500.0),
                id,
                2,
                4,
                kw,
                price,
                mapOf(
                    Connector.CCS2 to kw,
                ),
            ),
            along,
            300.0,
        )

    private class FakePlaces(val candidates: List<EnergyCandidate>) : PlacesFeed {
        override val available = true

        override suspend fun area(west: Double, south: Double, east: Double, north: Double) = emptyList<MapPlace>()

        override suspend fun along(
            route: List<GeoPoint>,
            kind: PlaceKind,
            from: Double,
            to: Double,
            corridorMeters: Double,
        ) =
            candidates.filter { it.alongMeters in from..to }
    }

    /** Each stop costs [detourS] seconds. */
    private class FakeRouter(val base: Route, val detourS: (List<Place>) -> Double) : Router {
        override suspend fun routes(
            from: GeoPoint,
            to: Place,
            options: RouteOptions,
            heading: Double?,
            alternates: Int,
        ) =
            listOf(base.copy(durationSeconds = base.durationSeconds + detourS(options.via)))
    }

    private val ev = VehicleEnergy(true, percent = 50.0, rangeMeters = 150_000.0, connectors = setOf(Connector.CCS2))

    @Test
    fun `plans the best charger in reach and skips one with a long detour`() =
        runTest {
            val best = charger("best", 100_000.0, 300, 0.49)
            val cheapSlow = charger("slow", 100_000.0, 50, 0.39)
            val far = charger("far-away", 110_000.0, 350, 0.39)
            val router = FakeRouter(route) { via -> if (via.any { it.name == "far-away" }) 900.0 else 300.0 }
            val stops =
                EnergyStops(
                    FakePlaces(listOf(best, cheapSlow, far)),
                    router,
                ).plan(route, ev, RouteOptions(), emptyList())
            assertEquals(listOf("best"), stops.map { it.info.id })
        }

    @Test
    fun `no stop when the range is enough`() =
        runTest {
            val full = ev.copy(percent = 90.0, rangeMeters = 400_000.0)
            val stops =
                EnergyStops(
                    FakePlaces(listOf(charger("a", 100_000.0, 300, 0.5))),
                    FakeRouter(route) {
                        0.0
                    },
                ).plan(route, full, RouteOptions(), emptyList())
            assertTrue(stops.isEmpty())
        }

    @Test
    fun `own stops and energy stops are kept in driving order`() {
        val own = Place("Koffie", "", GeoPoint(52.0, 6.5))
        val stop =
            EnergyStop(
                Place("Laden", "", GeoPoint(52.0, 5.5)),
                MapPlace("x", PlaceKind.CHARGING, GeoPoint(52.0, 5.5), null),
                34_000.0,
            )
        assertEquals(listOf("Laden", "Koffie"), EnergyStops.ordered(route, listOf(own), listOf(stop)).map { it.name })
    }
}
