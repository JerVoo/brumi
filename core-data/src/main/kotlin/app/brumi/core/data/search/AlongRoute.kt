package app.brumi.core.data.search

import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Place
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Where along the route (from the car) to look for places. */
private val AHEAD_SAMPLES_METERS = listOf(0.0, 3_000.0, 8_000.0, 15_000.0, 25_000.0, 40_000.0)
private const val NEAR_ROUTE_METERS = 2_500.0
private const val MAX_ALONG = 12
private const val PER_STRETCH = 2

/**
 * Places of [category] near points ahead on the route ([points]) from [from], in driving order. Used for stops
 * on the phone and in the car.
 */
suspend fun PlaceSearch.alongRoute(
    category: PlaceCategory,
    points: List<GeoPoint>,
    from: GeoPoint,
): List<Place> {
    val start = points.indices.minByOrNull { points[it].distanceTo(from) } ?: 0
    val samples = mutableListOf<GeoPoint>()
    var along = 0.0
    var nextAt = 0.0
    for (i in start until points.size) {
        if (i > start) along += points[i - 1].distanceTo(points[i])
        if (along >= nextAt) {
            samples += points[i]
            nextAt = AHEAD_SAMPLES_METERS.firstOrNull { it > along } ?: break
        }
    }
    val found = coroutineScope { samples.map { p -> async { p to nearby(category, p, limit = 5) } }.awaitAll() }
    return found
        // A few per stretch, so the list covers the road ahead instead of only the first kilometres.
        .flatMap { (p, places) -> places.filter { it.point.distanceTo(p) < NEAR_ROUTE_METERS }.take(PER_STRETCH) }
        .distinctBy { it.name + it.point }
        .take(MAX_ALONG)
}
