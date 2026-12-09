package app.brumi.core.data.routing

import app.brumi.core.data.network.ServiceException
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Place
import app.brumi.core.model.Route
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import kotlin.math.abs

/** A route the driver can pick in the route preview. */
data class RouteChoice(
    val label: String,
    val route: Route,
)

/**
 * Plans the choices for the route preview: the fastest route, a route without motorways (when the driver
 * does not already avoid them), the shortest route (least distance, usually the most economical) and the
 * router's alternatives. At most [MAX_CHOICES], no near-duplicates.
 */
class RoutePlanner
    @Inject
    constructor(
        private val router: Router,
    ) {
        suspend fun choices(
            from: GeoPoint,
            to: Place,
            options: RouteOptions,
        ): List<RouteChoice> =
            coroutineScope {
                val main = async { router.routes(from, to, options, alternates = 2) }
                val noMotorway =
                    if (options.avoidMotorways) {
                        null
                    } else {
                        async {
                            try {
                                router.route(from, to, options.copy(avoidMotorways = true))
                            } catch (_: ServiceException) {
                                null
                            }
                        }
                    }
                val shortest =
                    async {
                        try {
                            router.route(from, to, options.copy(shortest = true))
                        } catch (_: ServiceException) {
                            null
                        }
                    }
                combine(main.await(), noMotorway?.await(), shortest.await())
            }

        companion object {
            const val MAX_CHOICES = 3

            /** Routes whose length differs less than this fraction count as the same route. */
            private const val SAME_ROUTE = 0.02

            fun combine(
                routes: List<Route>,
                noMotorway: Route?,
                shortest: Route? = null,
            ): List<RouteChoice> {
                val result = mutableListOf(RouteChoice("Snelste", routes.first()))

                fun isNew(r: Route) =
                    result.none { abs(it.route.lengthMeters - r.lengthMeters) <= it.route.lengthMeters * SAME_ROUTE }
                if (noMotorway != null && isNew(noMotorway)) result += RouteChoice("Zonder snelweg", noMotorway)
                if (shortest != null && isNew(shortest) && result.size < MAX_CHOICES) {
                    result += RouteChoice("Kortste", shortest)
                }
                routes.drop(1).filter(::isNew).forEach {
                    if (result.size <
                        MAX_CHOICES
                    ) {
                        result += RouteChoice("Alternatief", it)
                    }
                }
                return result.take(MAX_CHOICES).sortedBy { it.route.durationSeconds }
            }
        }
    }
