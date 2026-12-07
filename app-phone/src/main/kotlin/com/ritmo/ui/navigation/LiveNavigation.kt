package com.ritmo.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ritmo.core.data.network.ServiceException
import com.ritmo.core.data.routing.Router
import com.ritmo.core.data.routing.SpeedLimits
import com.ritmo.core.data.settings.SettingsRepository
import com.ritmo.core.data.settings.routeOptions
import com.ritmo.core.map.MapCamera
import com.ritmo.core.map.overviewCamera
import com.ritmo.core.model.Format
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Germany
import com.ritmo.core.model.Maneuver
import com.ritmo.core.model.ReportType
import com.ritmo.core.model.Route
import com.ritmo.core.model.ToastMessage
import com.ritmo.core.navigation.LocationFix
import com.ritmo.core.navigation.NavigationEngine
import com.ritmo.core.navigation.NavigationUpdate
import com.ritmo.core.navigation.RouteSimulator
import com.ritmo.core.navigation.UpcomingManeuver
import com.ritmo.core.navigation.VoiceGuide
import com.ritmo.trip.LocationSource
import com.ritmo.trip.TripForeground
import com.ritmo.trip.TripNotice
import com.ritmo.trip.TripRepository
import com.ritmo.trip.VoiceSpeaker
import com.ritmo.ui.LiveNavigationDest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LiveNavigationState(
    val route: Route? = null,
    val update: NavigationUpdate? = null,
    val toast: ToastMessage? = null,
    val arrived: Boolean = false,
    /** Maneuvers still ahead, refreshed with each position. */
    val ahead: List<UpcomingManeuver> = emptyList(),
    val error: String? = null,
)

/**
 * Real turn-by-turn navigation: follows the planned route with GPS fixes (or the simulator),
 * recalculates when the driver leaves the route and detects arrival.
 */
@HiltViewModel
class LiveNavigationViewModel
    @Inject
    constructor(
        savedState: SavedStateHandle,
        private val trip: TripRepository,
        private val router: Router,
        private val speedLimits: SpeedLimits,
        private val location: LocationSource,
        private val speaker: VoiceSpeaker,
        private val foreground: TripForeground,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val spoken =
            settings.settings
                .map { it.spokenInstructions }
                .onEach { if (!it) speaker.stop() }
                .stateIn(viewModelScope, SharingStarted.Eagerly, true)
        private val simulate = savedState.toRoute<LiveNavigationDest>().simulate
        private val _state = MutableStateFlow(LiveNavigationState(route = trip.route))
        val state: StateFlow<LiveNavigationState> = _state
        private var job: Job? = null
        private var rerouting = false
        private var lastReroute = 0L

        init {
            trip.route?.let { follow(it, simulatedFrom = 0.0) }
                ?: run { _state.value = LiveNavigationState(error = "Geen route") }
        }

        private fun follow(route: Route, simulatedFrom: Double) {
            job?.cancel()
            val engine = NavigationEngine(route)
            val voice = VoiceGuide(route)
            viewModelScope.launch {
                // Without limits the trip simply shows no speed sign.
                engine.speedProfile =
                    try {
                        speedLimits.along(route)
                    } catch (_: ServiceException) {
                        null
                    }
            }
            _state.update { it.copy(route = route) }
            job =
                viewModelScope.launch {
                    fixes(route, simulatedFrom).collect { fix ->
                        val u = engine.update(fix)
                        _state.update { it.copy(update = u, ahead = engine.upcoming(u.distanceAlongMeters)) }
                        voice.next(u)?.let { if (spoken.value) speaker.speak(it) }
                        foreground.show(notice(u, route))
                        if (u.arrived) {
                            _state.update {
                                it.copy(
                                    arrived = true,
                                    toast = ToastMessage("Je bent aangekomen bij ${route.destination.name}"),
                                )
                            }
                            foreground.stop()
                            job?.cancel()
                        } else if (u.offRoute) {
                            reroute(fix.point, fix.bearing)
                        }
                    }
                }
        }

        private fun fixes(route: Route, from: Double): Flow<LocationFix> =
            if (simulate) RouteSimulator(route, speedUp = SIMULATION_SPEED_UP).fixes(from) else location.fixes()

        private fun reroute(
            from: GeoPoint,
            heading: Double?,
        ) {
            val now = System.currentTimeMillis()
            val destination = trip.destination ?: return
            if (rerouting || now - lastReroute < 10_000) return
            rerouting = true
            lastReroute = now
            viewModelScope.launch {
                try {
                    val options = settings.settings.first().routeOptions
                    val route = router.route(from, destination, options, heading)
                    trip.route = route
                    _state.update { it.copy(toast = ToastMessage("Nieuwe route berekend")) }
                    follow(route, simulatedFrom = 0.0)
                } catch (e: ServiceException) {
                    _state.update { it.copy(toast = ToastMessage("Nieuwe route lukt niet: ${e.message}")) }
                } finally {
                    rerouting = false
                }
            }
        }

        fun toast(message: ToastMessage?) = _state.update { it.copy(toast = message) }

        override fun onCleared() {
            speaker.stop()
            foreground.stop()
        }

        /** "300 m · Sla rechtsaf de Domstraat op", with the arrival below. */
        private fun notice(
            u: NavigationUpdate,
            route: Route,
        ): TripNotice {
            val action =
                route.maneuvers.getOrNull(u.maneuverIndex)?.let {
                    if (it.maneuver ==
                        Maneuver.ARRIVE
                    ) {
                        "Bestemming"
                    } else {
                        VoiceGuide.action(it).replaceFirstChar { c -> c.uppercase() }
                    }
                } ?: route.destination.name
            val eta = u.state.eta
            return TripNotice(
                title = "${Format.distance(u.state.instruction.distanceMeters)} · $action",
                text = "${route.destination.name} · ${Format.minutes(
                    eta.remainingMinutes,
                )} · aankomst ${eta.arrivalTime}",
            )
        }

        companion object {
            /** The simulated car drives twice as fast as real time, so a demo trip does not take too long. */
            const val SIMULATION_SPEED_UP = 2.0
        }
    }

/** The overview sheet covers the lower half, so the whole route has to fit in the top part. */
private const val OVERVIEW_ZOOM_OUT = 0.8

@Composable
fun LiveNavigationRoute(
    spokenInstructions: Boolean,
    showTraffic: Boolean,
    onToggleSound: () -> Unit,
    onOpenMenu: () -> Unit,
    onStop: () -> Unit,
    viewModel: LiveNavigationViewModel = hiltViewModel(),
) {
    val live by viewModel.state.collectAsStateWithLifecycle()
    var follow by rememberSaveable { mutableStateOf(true) }
    var reportOpen by rememberSaveable { mutableStateOf(false) }
    var overviewOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(live.toast) {
        if (live.toast != null) {
            delay(3_500)
            viewModel.toast(null)
        }
    }
    LaunchedEffect(live.arrived) {
        if (live.arrived) {
            delay(6_000)
            onStop()
        }
    }
    val update = live.update ?: return LoadingNavigation(live.error, onStop)
    val nav = update.state
    NavigationScreen(
        state =
            NavigationScreenState(
                nav = nav,
                spokenInstructions = spokenInstructions,
                showTraffic = showTraffic,
                reportOpen = reportOpen,
                toast = live.toast,
                camera =
                    live.route?.takeIf { overviewOpen }?.let { r ->
                        overviewCamera(r.points).let {
                            it.copy(
                                zoom =
                                    it.zoom - OVERVIEW_ZOOM_OUT,
                            )
                        }
                    }
                        ?: MapCamera(
                            target = update.snapped,
                            zoom = if (nav.onMotorway) 15.5 else 16.8,
                            bearing = update.bearing,
                            tilt = 45.0,
                            follow = follow,
                        ),
                routePoints = live.route?.points.orEmpty(),
                enforcementRestricted = Germany.enforcementRestricted(update.snapped),
                overview =
                    if (overviewOpen) {
                        RouteOverview.of(
                            live.route
                                ?.destination
                                ?.name
                                .orEmpty(),
                            nav.eta,
                            live.ahead,
                        )
                    } else {
                        null
                    },
            ),
        actions =
            NavigationActions(
                onReport = { reportOpen = true },
                onReportType = { type: ReportType ->
                    reportOpen = false
                    viewModel.toast(ToastMessage("${type.label} gemeld. Bedankt!", undoLabel = "Ongedaan maken"))
                },
                onCloseReport = { reportOpen = false },
                onToggleSound = {
                    onToggleSound()
                    viewModel.toast(
                        ToastMessage(
                            if (spokenInstructions) "Gesproken instructies uit" else "Gesproken instructies aan",
                        ),
                    )
                },
                onLocate = { follow = true },
                onEta = { overviewOpen = true },
                onCloseOverview = { overviewOpen = false },
                onMapMoved = { follow = false },
                onOpenMenu = onOpenMenu,
                onStop = onStop,
                onUndoToast = { viewModel.toast(ToastMessage("Melding ingetrokken")) },
            ),
    )
}
