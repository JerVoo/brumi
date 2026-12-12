package app.brumi.core.data

import app.brumi.core.data.road.RoadReports
import app.brumi.core.data.routing.EnforcementAvoidingRouter
import app.brumi.core.data.routing.RouteOptions
import app.brumi.core.data.routing.Router
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Place
import app.brumi.core.model.ReportType
import app.brumi.core.model.RoadReport
import app.brumi.core.model.Route
import app.brumi.core.model.RouteReport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class EnforcementAvoidingRouterTest {
    private val to = Place("B", "", GeoPoint(52.0, 5.2))
    private val camera = GeoPoint(52.0, 5.1)
    private val germanCamera = GeoPoint(51.5, 7.0)

    /** The direct route passes a camera; with it excluded the router goes round by another way. */
    private class FakeRouter : Router {
        val asked = mutableListOf<List<GeoPoint>>()

        override suspend fun routes(
            from: GeoPoint,
            to: Place,
            options: RouteOptions,
            heading: Double?,
            alternates: Int,
        ): List<Route> {
            asked += options.avoid
            val length = if (options.avoid.isEmpty()) 13_700.0 else 19_000.0
            return listOf(Route(listOf(from, to.point), emptyList(), length, 600.0, to))
        }
    }

    private fun reports(vararg on: GeoPoint) =
        object : RoadReports {
            override val available = true

            override suspend fun report(type: ReportType, subtype: String?, at: GeoPoint, heading: Double?) = error("")

            override suspend fun confirm(id: String, stillThere: Boolean) = Unit

            override suspend fun withdraw(id: String) = Unit

            override suspend fun setSubtype(id: String, subtype: String?) = Unit

            // Only the direct route (13.7 km) passes them.
            override suspend fun along(route: Route) =
                if (route.lengthMeters > 15_000) {
                    emptyList()
                } else {
                    on.mapIndexed { i, p ->
                        RouteReport(RoadReport("$i", ReportType.SPEED_CAMERA, null, p, 90.0, source = "ndw"), 3_000.0)
                    }
                }
        }

    @Test
    fun `goes round a camera when asked, however far`() =
        runBlocking {
            val router = FakeRouter()
            val route =
                EnforcementAvoidingRouter(router, reports(camera))
                    .route(GeoPoint(52.0, 5.0), to, RouteOptions(avoidEnforcement = true))
            assertEquals(19_000.0, route.lengthMeters, 0.1)
            assertEquals(listOf(emptyList(), listOf(camera)), router.asked)
        }

    @Test
    fun `leaves cameras alone without the setting, and never uses German ones`() =
        runBlocking {
            val plain = FakeRouter()
            EnforcementAvoidingRouter(plain, reports(camera)).route(GeoPoint(52.0, 5.0), to, RouteOptions())
            assertEquals(1, plain.asked.size)
            val germany = FakeRouter()
            EnforcementAvoidingRouter(germany, reports(germanCamera))
                .route(GeoPoint(52.0, 5.0), to, RouteOptions(avoidEnforcement = true))
            assertEquals(1, germany.asked.size)
        }
}
