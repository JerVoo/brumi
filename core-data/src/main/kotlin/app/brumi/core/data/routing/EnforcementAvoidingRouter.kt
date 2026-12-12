package app.brumi.core.data.routing

import app.brumi.core.data.network.ServiceException
import app.brumi.core.data.road.RoadReports
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Germany
import app.brumi.core.model.Place
import app.brumi.core.model.Route
import kotlin.coroutines.cancellation.CancellationException

/**
 * Keeps routes clear of speed cameras, police and average speed checks when the driver asks for it
 * ([RouteOptions.avoidEnforcement]), however far the way round: plan, see which of them are on the route, exclude
 * those spots and plan again, a few rounds at most. Never in Germany, where Brumi may not use them at all. When no
 * way round exists, the last route stands.
 */
class EnforcementAvoidingRouter(
    private val router: Router,
    private val reports: RoadReports,
) : Router {
    override suspend fun routes(
        from: GeoPoint,
        to: Place,
        options: RouteOptions,
        heading: Double?,
        alternates: Int,
    ): List<Route> {
        var result = router.routes(from, to, options, heading, alternates)
        if (!options.avoidEnforcement || !reports.available) return result
        var avoid = options.avoid
        repeat(MAX_ROUNDS) {
            val spots =
                try {
                    reports
                        .along(result.first())
                        .filter { it.report.type.isEnforcement && !Germany.enforcementRestricted(it.report.point) }
                        .map { it.report.point }
                        .filter { p -> avoid.none { it.distanceTo(p) < SAME_SPOT_M } }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return result
                }
            if (spots.isEmpty()) return result
            avoid = avoid + spots
            result =
                try {
                    router.routes(from, to, options.copy(avoid = avoid), heading, alternates)
                } catch (_: ServiceException) {
                    return result
                }
        }
        return result
    }

    override val hasCurvy: Boolean get() = router.hasCurvy

    override suspend fun roadDistances(from: GeoPoint, to: List<GeoPoint>): List<Int?> = router.roadDistances(from, to)

    private companion object {
        /** Each round can bring the route past other cameras; after this many it stays as it is. */
        const val MAX_ROUNDS = 4
        const val SAME_SPOT_M = 10.0
    }
}
