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
    /** For the three standard choices: which one. */
    val preference: RoutePreference? = null,
)

/**
 * Plans the choices for the route preview: always the fastest, the shortest and the economical route (the same
 * route under more names when they coincide), a route without motorways when it differs and the driver does not
 * already avoid them, and one of the router's own alternatives.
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
                val main =
                    async {
                        router.routes(
                            from,
                            to,
                            options.copy(preference = RoutePreference.FASTEST),
                            alternates = 2,
                        )
                    }

                fun other(o: RouteOptions) =
                    async {
                        try {
                            router.route(from, to, o)
                        } catch (_: ServiceException) {
                            null
                        }
                    }
                val shortest = other(options.copy(preference = RoutePreference.SHORTEST))
                val eco = other(options.copy(preference = RoutePreference.ECO))
                val noMotorway = if (options.avoidMotorways) null else other(options.copy(avoidMotorways = true))
                combine(main.await(), noMotorway?.await(), shortest.await(), eco.await())
            }

        companion object {
            /** Routes whose length differs less than this fraction count as the same route. */
            private const val SAME_ROUTE = 0.02

            /** Snelste, Kortste and Eco always (falling back to the fastest), then the extras that differ. */
            fun combine(
                routes: List<Route>,
                noMotorway: Route?,
                shortest: Route? = null,
                eco: Route? = null,
            ): List<RouteChoice> {
                val fastest = routes.first()
                val result =
                    mutableListOf(
                        RouteChoice(RoutePreference.FASTEST.label, fastest, RoutePreference.FASTEST),
                        RouteChoice(RoutePreference.SHORTEST.label, shortest ?: fastest, RoutePreference.SHORTEST),
                        RouteChoice(RoutePreference.ECO.label, eco ?: fastest, RoutePreference.ECO),
                    )

                fun isNew(r: Route) =
                    result.none { abs(it.route.lengthMeters - r.lengthMeters) <= it.route.lengthMeters * SAME_ROUTE }
                if (noMotorway != null && isNew(noMotorway)) result += RouteChoice("Zonder snelweg", noMotorway)
                routes.drop(1).firstOrNull(::isNew)?.let { result += RouteChoice("Alternatief", it) }
                return result
            }
        }
    }
