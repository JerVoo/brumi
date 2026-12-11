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
    /** Which of the three standard choices this route is; more than one when they are the same route. */
    val preferences: Set<RoutePreference> = emptySet(),
)

/**
 * Plans the choices for the route preview: the fastest, the shortest, the economical and the scenic route (one choice under
 * more names when they are the same route), a route without motorways when it differs and the driver does not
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
                val tourist = other(options.copy(preference = RoutePreference.TOURIST))
                val curvy = if (router.hasCurvy) other(options.copy(preference = RoutePreference.CURVY)) else null
                val noMotorway = if (options.avoidMotorways) null else other(options.copy(avoidMotorways = true))
                combine(
                    main.await(),
                    noMotorway?.await(),
                    shortest.await(),
                    eco.await(),
                    tourist.await(),
                    curvy?.await(),
                )
            }

        companion object {
            /** Routes whose length differs less than this fraction count as the same route. */
            private const val SAME_ROUTE = 0.02

            /**
             * Snelste, Kortste, Eco and Toeristisch (falling back to the fastest) and Bochtig when there is one; standard routes that are the same become one
             * choice, "Snelste · kortste". Then the extras that differ from all of them.
             */
            fun combine(
                routes: List<Route>,
                noMotorway: Route?,
                shortest: Route? = null,
                eco: Route? = null,
                tourist: Route? = null,
                curvy: Route? = null,
            ): List<RouteChoice> {
                val fastest = routes.first()
                val result = mutableListOf<RouteChoice>()

                fun same(a: Route, b: Route) = abs(a.lengthMeters - b.lengthMeters) <= a.lengthMeters * SAME_ROUTE

                fun isNew(r: Route) = result.none { same(it.route, r) }
                listOfNotNull(
                    RoutePreference.FASTEST to fastest,
                    RoutePreference.SHORTEST to (shortest ?: fastest),
                    RoutePreference.ECO to (eco ?: fastest),
                    RoutePreference.TOURIST to (tourist ?: fastest),
                    // Only when GraphHopper gave one: no stand-in under this name.
                    curvy?.let { RoutePreference.CURVY to it },
                ).forEach { (preference, route) ->
                    val i = result.indexOfFirst { same(it.route, route) }
                    if (i < 0) {
                        result += RouteChoice(preference.label, route, setOf(preference))
                    } else {
                        val merged = result[i].preferences + preference
                        result[i] = result[i].copy(label = label(merged), preferences = merged)
                    }
                }
                if (noMotorway != null && isNew(noMotorway)) result += RouteChoice("Zonder snelweg", noMotorway)
                routes.drop(1).firstOrNull(::isNew)?.let { result += RouteChoice("Alternatief", it) }
                return result
            }

            /** "Snelste · kortste · eco", in the standard order. */
            private fun label(preferences: Set<RoutePreference>): String =
                RoutePreference.entries
                    .filter { it in preferences }
                    .mapIndexed { i, p -> if (i == 0) p.label else p.label.lowercase() }
                    .joinToString(" · ")
        }
    }
