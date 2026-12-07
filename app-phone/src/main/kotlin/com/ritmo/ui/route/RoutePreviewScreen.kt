package com.ritmo.ui.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ritmo.core.data.history.HistoryRepository
import com.ritmo.core.data.history.RecentDestination
import com.ritmo.core.data.network.ServiceException
import com.ritmo.core.data.routing.Router
import com.ritmo.core.map.MapAnchor
import com.ritmo.core.map.MapCamera
import com.ritmo.core.map.ThemedMap
import com.ritmo.core.model.Format
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Place
import com.ritmo.core.model.Route
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.slots.ActionButtonParams
import com.ritmo.core.theme.slots.ButtonEmphasis
import com.ritmo.trip.LocationSource
import com.ritmo.trip.TripRepository
import com.ritmo.ui.components.isLandscape
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt

data class RoutePreviewState(
    val destination: Place? = null,
    val start: GeoPoint = LocationSource.DEMO_START,
    val demoStart: Boolean = false,
    val route: Route? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class RoutePreviewViewModel
    @Inject
    constructor(
        private val router: Router,
        private val location: LocationSource,
        private val trip: TripRepository,
        private val history: HistoryRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(RoutePreviewState(destination = trip.destination))
        val state: StateFlow<RoutePreviewState> = _state

        init {
            compute()
        }

        fun compute() {
            val destination =
                trip.destination
                    ?: return run {
                        _state.value =
                            RoutePreviewState(
                                loading = false,
                                error = "Geen bestemming gekozen",
                            )
                    }
            val start = location.startPoint()
            _state.value = RoutePreviewState(destination, start.point, start.isDemo, loading = true)
            viewModelScope.launch {
                _state.value =
                    try {
                        val route = router.route(start.point, destination)
                        trip.route = route
                        _state.value.copy(route = route, loading = false)
                    } catch (e: ServiceException) {
                        _state.value.copy(loading = false, error = e.message)
                    }
            }
        }

        /** Remembers the destination on this device (never on the server). */
        fun started() {
            val s = _state.value
            val d = s.destination ?: return
            viewModelScope.launch {
                history.add(
                    RecentDestination(
                        name = d.name,
                        address = d.detail,
                        latitude = d.point.lat,
                        longitude = d.point.lon,
                        visitedAtEpochMillis = System.currentTimeMillis(),
                        distanceMeters = s.route?.lengthMeters?.roundToInt() ?: 0,
                    ),
                )
            }
        }
    }

@Composable
fun RoutePreviewRoute(
    showSimulate: Boolean,
    onBack: () -> Unit,
    onStart: (simulate: Boolean) -> Unit,
    viewModel: RoutePreviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RoutePreviewScreen(
        state = state,
        showSimulate = showSimulate,
        onBack = onBack,
        onRetry = viewModel::compute,
        onStart = { simulate ->
            viewModel.started()
            onStart(simulate)
        },
    )
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun RoutePreviewScreen(
    state: RoutePreviewState,
    showSimulate: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStart: (simulate: Boolean) -> Unit,
) {
    val t = RitmoTheme.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = isLandscape
        val route = state.route
        val camera =
            route?.let { overview(it.points) }
                ?: MapCamera(state.destination?.point ?: state.start, zoom = 13.0)
        ThemedMap(
            Modifier.fillMaxSize(),
            camera = camera,
            route = route?.points.orEmpty(),
            anchor = if (landscape) MapAnchor(0.68f, 0.5f) else MapAnchor(0.5f, 0.36f),
            showVehicle = false,
            placeholderRoute = true,
        )
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
            t.slots.actionButton(
                ActionButtonParams(null, "back", onBack, contentDescription = "Terug"),
                Modifier.align(Alignment.TopStart),
            )
            Column(
                Modifier
                    .align(if (landscape) Alignment.BottomStart else Alignment.BottomCenter)
                    .then(if (landscape) Modifier.width(380.dp) else Modifier.fillMaxWidth())
                    .themedSurface()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    t.typography.transform(state.destination?.name ?: "Route"),
                    style = t.typography.headline,
                    color = t.colors.onPanel,
                )
                state.destination?.detail?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = t.typography.caption, color = t.colors.onPanelMuted)
                }
                when {
                    state.loading -> Text("Route berekenen…", style = t.typography.body, color = t.colors.onPanel)
                    state.error != null -> Text(state.error, style = t.typography.body, color = t.colors.onPanel)
                    route != null -> {
                        val minutes = (route.durationSeconds / 60).roundToInt()
                        val arrival = LocalTime.now().plusSeconds(route.durationSeconds.toLong()).format(TIME)
                        Text(
                            t.typography.transform(
                                "${Format.minutes(
                                    minutes,
                                )} · ${Format.distance(route.lengthMeters.roundToInt())} · aankomst $arrival",
                            ),
                            style = t.typography.title,
                            color = t.colors.positiveText,
                        )
                    }
                }
                if (state.demoStart) {
                    Text(
                        "Start vanaf Utrecht Centraal: je eigen locatie is niet bekend of ligt buiten Nederland, België, Luxemburg en Duitsland.",
                        style = t.typography.caption,
                        color = t.colors.onPanelMuted,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.error != null) {
                        t.slots.actionButton(
                            ActionButtonParams("Opnieuw", null, onRetry, ButtonEmphasis.Primary),
                            Modifier,
                        )
                    } else if (route != null) {
                        t.slots.actionButton(
                            ActionButtonParams("Start", null, {
                                onStart(false)
                            }, ButtonEmphasis.Primary, prominent = true),
                            Modifier,
                        )
                        if (showSimulate) {
                            t.slots.actionButton(ActionButtonParams("Simuleer rit", null, { onStart(true) }), Modifier)
                        }
                    }
                }
            }
        }
    }
}

/** Camera that shows the whole route. */
private fun overview(points: List<GeoPoint>): MapCamera {
    val minLat = points.minOf { it.lat }
    val maxLat = points.maxOf { it.lat }
    val minLon = points.minOf { it.lon }
    val maxLon = points.maxOf { it.lon }
    val center = GeoPoint((minLat + maxLat) / 2, (minLon + maxLon) / 2)
    val spanMeters =
        maxOf(
            GeoPoint(minLat, minLon).distanceTo(GeoPoint(maxLat, minLon)),
            GeoPoint(minLat, minLon).distanceTo(GeoPoint(minLat, maxLon)) * 0.6,
            300.0,
        )
    // At zoom 15 about 1.5 m per dp (512 px tiles) at our latitudes; a phone shows about 360 dp of map next to the panel.
    val metersPerDpAt15 = 78_271.5 * cos(Math.toRadians(center.lat)) / 32_768.0
    val zoom = 15 - ln(spanMeters * 1.5 / (metersPerDpAt15 * 360)) / ln(2.0)
    return MapCamera(center, zoom = zoom.coerceIn(5.0, 16.0))
}
