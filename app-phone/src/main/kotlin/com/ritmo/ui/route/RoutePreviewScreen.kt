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
import com.ritmo.core.data.road.RoadReports
import com.ritmo.core.data.road.TrafficFeed
import com.ritmo.core.data.routing.RouteChoice
import com.ritmo.core.data.routing.RoutePlanner
import com.ritmo.core.data.settings.SettingsRepository
import com.ritmo.core.data.settings.routeOptions
import com.ritmo.core.map.MapAnchor
import com.ritmo.core.map.MapCamera
import com.ritmo.core.map.ThemedMap
import com.ritmo.core.map.overviewCamera
import com.ritmo.core.model.Format
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Germany
import com.ritmo.core.model.Place
import com.ritmo.core.model.ReportType
import com.ritmo.core.model.Route
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.slots.ActionButtonParams
import com.ritmo.core.theme.slots.ButtonEmphasis
import com.ritmo.trip.LocationSource
import com.ritmo.trip.TripMode
import com.ritmo.trip.TripRepository
import com.ritmo.ui.components.ListRow
import com.ritmo.ui.components.isLandscape
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.roundToInt

data class RoutePreviewState(
    val destination: Place? = null,
    val start: GeoPoint = LocationSource.DEMO_START,
    val demoStart: Boolean = false,
    val choices: List<RouteChoice> = emptyList(),
    val selected: Int = 0,
    val loading: Boolean = true,
    val error: String? = null,
    /** A recorded GPS track is loaded (developer setting). */
    val canReplay: Boolean = false,
    /** Speed cameras and roadworks per route choice (index), once the Ritmo server answered. */
    val onRoute: Map<Int, OnRoute> = emptyMap(),
) {
    val route: Route? get() = choices.getOrNull(selected)?.route
}

@HiltViewModel
class RoutePreviewViewModel
    @Inject
    constructor(
        private val planner: RoutePlanner,
        private val location: LocationSource,
        private val trip: TripRepository,
        private val history: HistoryRepository,
        private val settings: SettingsRepository,
        private val reports: RoadReports,
        private val traffic: TrafficFeed,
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
            _state.value =
                RoutePreviewState(
                    destination,
                    start.point,
                    start.isDemo,
                    loading = true,
                    canReplay =
                        trip.replayTrack != null,
                )
            viewModelScope.launch {
                _state.value =
                    try {
                        val options =
                            settings.settings
                                .first()
                                .routeOptions
                                .copy(via = trip.stops.value)
                        val choices = planner.choices(start.point, destination, options)
                        trip.route = choices.first().route
                        countOnRoute(choices)
                        _state.value.copy(choices = choices, selected = 0, loading = false)
                    } catch (e: ServiceException) {
                        _state.value.copy(loading = false, error = e.message)
                    }
            }
        }

        /** Cameras (not where they may not be shown) and roadworks along each choice; without a server: nothing. */
        private fun countOnRoute(choices: List<RouteChoice>) {
            if (!reports.available && !traffic.available) return
            choices.forEachIndexed { i, c ->
                viewModelScope.launch {
                    val cameras =
                        runCatching { if (reports.available) reports.along(c.route) else emptyList() }
                            .getOrDefault(emptyList())
                            .count { it.report.type.isEnforcement && !Germany.enforcementRestricted(it.report.point) }
                    val works =
                        runCatching { if (traffic.available) traffic.along(c.route).events else emptyList() }
                            .getOrDefault(emptyList())
                            .count { it.type == ReportType.ROADWORK }
                    _state.update { it.copy(onRoute = it.onRoute + (i to OnRoute(cameras, works))) }
                }
            }
        }

        fun select(index: Int) {
            val choice = _state.value.choices.getOrNull(index) ?: return
            trip.route = choice.route
            _state.update { it.copy(selected = index) }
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
    onStart: (TripMode) -> Unit,
    viewModel: RoutePreviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RoutePreviewScreen(
        state = state,
        showSimulate = showSimulate,
        onBack = onBack,
        onRetry = viewModel::compute,
        onSelect = viewModel::select,
        onStart = { mode ->
            viewModel.started()
            onStart(mode)
        },
    )
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")

/** Speed cameras and roadworks on one route choice. */
data class OnRoute(val cameras: Int, val roadworks: Int) {
    /** "2 flitsers · 1 werkvak"; empty when there are none. */
    val text: String
        get() =
            listOfNotNull(
                cameras.takeIf { it > 0 }?.let { if (it == 1) "1 flitser" else "$it flitsers" },
                roadworks.takeIf { it > 0 }?.let { if (it == 1) "1 werkvak" else "$it werkvakken" },
            ).joinToString(" · ")
}

/** "16 min · 4,0 km · aankomst 07:53", with cameras and roadworks when known. */
private fun summary(
    route: Route,
    onRoute: OnRoute? = null,
): String {
    val minutes = (route.durationSeconds / 60).roundToInt()
    val arrival = LocalTime.now().plusSeconds(route.durationSeconds.toLong()).format(TIME)
    val base = "${Format.minutes(minutes)} · ${Format.distance(route.lengthMeters.roundToInt())} · aankomst $arrival"
    return onRoute?.text?.takeIf { it.isNotEmpty() }?.let { "$base\n$it" } ?: base
}

@Composable
fun RoutePreviewScreen(
    state: RoutePreviewState,
    showSimulate: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStart: (TripMode) -> Unit,
    onSelect: (Int) -> Unit = {},
) {
    val t = RitmoTheme.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = isLandscape
        val route = state.route
        val camera =
            route?.let {
                overviewCamera(state.choices.flatMap { c -> c.route.points }).let { c ->
                    c.copy(
                        zoom =
                            c.zoom - 0.4,
                    )
                }
            }
                ?: MapCamera(state.destination?.point ?: state.start, zoom = 13.0)
        ThemedMap(
            Modifier.fillMaxSize(),
            camera = camera,
            route = route?.points.orEmpty(),
            alternatives = state.choices.filterIndexed { i, _ -> i != state.selected }.map { it.route.points },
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
                    state.choices.size > 1 -> {
                        state.choices.forEachIndexed { i, c ->
                            ListRow(
                                title = c.label,
                                subtitle = summary(c.route),
                                trailing = state.onRoute[i]?.text?.ifEmpty { null },
                                selected = i == state.selected,
                                onClick = { onSelect(i) },
                            )
                        }
                    }
                    route != null ->
                        Text(
                            t.typography.transform(summary(route, state.onRoute[state.selected])),
                            style = t.typography.title,
                            color = t.colors.positiveText,
                        )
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
                                onStart(TripMode.GPS)
                            }, ButtonEmphasis.Primary, prominent = true),
                            Modifier,
                        )
                        if (showSimulate) {
                            t.slots.actionButton(
                                ActionButtonParams("Simuleer rit", null, { onStart(TripMode.SIMULATE) }),
                                Modifier,
                            )
                            if (state.canReplay) {
                                t.slots.actionButton(
                                    ActionButtonParams("Spoor", null, { onStart(TripMode.REPLAY) }),
                                    Modifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
