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
import com.ritmo.core.data.routing.LaneSource
import com.ritmo.core.data.routing.Router
import com.ritmo.core.data.routing.SpeedLimits
import com.ritmo.core.data.settings.AppSettings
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
import com.ritmo.core.navigation.TrackReplay
import com.ritmo.core.navigation.UpcomingManeuver
import com.ritmo.core.navigation.VoiceGuide
import com.ritmo.trip.LocationSource
import com.ritmo.trip.TripForeground
import com.ritmo.trip.TripMode
import com.ritmo.trip.TripNotice
import com.ritmo.trip.TripRepository
import com.ritmo.trip.TripSummary
import com.ritmo.trip.VoiceSpeaker
import com.ritmo.ui.LiveNavigationDest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.roundToInt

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
        private val laneSource: LaneSource,
        private val location: LocationSource,
        private val speaker: VoiceSpeaker,
        private val foreground: TripForeground,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val current =
            settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
        private val mode =
            TripMode.entries.firstOrNull { it.name == savedState.toRoute<LiveNavigationDest>().mode } ?: TripMode.GPS
        private val _state = MutableStateFlow(LiveNavigationState(route = trip.route))
        val state: StateFlow<LiveNavigationState> = _state
        private var fixJob: Job? = null
        private var engine: NavigationEngine? = null
        private var voice: VoiceGuide? = null
        private var rerouting = false
        private var lastReroute = 0L
        private var wasOverLimit = false

        // Trip statistics for the arrival screen.
        private val startedAt = System.currentTimeMillis()
        private var drivenMeters = 0.0
        private var lastPoint: GeoPoint? = null
        private var lastBearing: Double? = null
        private var passedStops = 0

        init {
            trip.reportsMade = 0
            trip.markUnfinished(null)
            viewModelScope.launch {
                settings.settings.collect { if (!it.spokenInstructions) speaker.stop() }
            }
            viewModelScope.launch {
                trip.stopsEdited.collect { lastPoint?.let { p -> reroute(p, lastBearing, force = true) } }
            }
            val route = trip.route
            if (route == null) {
                _state.value = LiveNavigationState(error = "Geen route")
            } else {
                follow(route)
                // GPS and a recorded track keep running across reroutes; the simulator drives the route itself.
                if (mode != TripMode.SIMULATE) collect(if (mode == TripMode.REPLAY) replay() else location.fixes())
            }
        }

        private fun follow(route: Route) {
            passedStops = 0
            val e = NavigationEngine(route)
            engine = e
            voice = VoiceGuide(route)
            viewModelScope.launch {
                // Without limits or lanes the trip simply shows no sign or lane arrows.
                e.speedProfile =
                    try {
                        speedLimits.along(route)
                    } catch (_: ServiceException) {
                        null
                    }
            }
            viewModelScope.launch {
                try {
                    e.setLanes(laneSource.along(route))
                } catch (_: ServiceException) {
                    // No lanes.
                }
            }
            _state.update { it.copy(route = route) }
            if (mode == TripMode.SIMULATE) {
                collect(RouteSimulator(route, speedUp = current.value.simulationSpeed.toDouble()).fixes())
            }
        }

        private fun replay(): Flow<LocationFix> =
            TrackReplay(trip.replayTrack.orEmpty(), speedUp = current.value.simulationSpeed.toDouble()).fixes()

        private fun collect(fixes: Flow<LocationFix>) {
            fixJob?.cancel()
            fixJob = viewModelScope.launch { fixes.collect(::onFix) }
        }

        private fun onFix(fix: LocationFix) {
            val e = engine ?: return
            val route = e.route
            lastPoint?.let { drivenMeters += it.distanceTo(fix.point) }
            lastPoint = fix.point
            trip.lastPosition = fix.point
            lastBearing = fix.bearing
            val raw = e.update(fix)
            // A stop on the way that is now behind us is done.
            val behind = route.maneuvers.take(raw.maneuverIndex).count { it.maneuver == Maneuver.WAYPOINT }
            while (passedStops < behind) {
                passedStops++
                trip.stopReached()
                _state.update { it.copy(toast = ToastMessage("Tussenstop bereikt")) }
            }
            val s = current.value
            val u = raw.copy(state = raw.state.copy(speed = raw.state.speed.copy(marginKmh = s.speedMarginKmh)))
            _state.update { it.copy(update = u, ahead = e.upcoming(u.distanceAlongMeters)) }
            voice?.next(u)?.let { if (s.spokenInstructions) speaker.speak(it) }
            val over = u.state.speed.isOverLimit
            if (over && !wasOverLimit && s.speedWarningSound) speaker.beep()
            wasOverLimit = over
            foreground.show(notice(u, route))
            if (u.arrived) {
                arrive(route, u)
            } else if (u.offRoute) {
                reroute(fix.point, fix.bearing)
            }
        }

        private fun arrive(route: Route, u: NavigationUpdate) {
            fixJob?.cancel()
            foreground.stop()
            trip.lastSummary =
                TripSummary(
                    destination = route.destination,
                    arrivalTime = LocalTime.now().format(TIME),
                    drivenMeters = drivenMeters.roundToInt().coerceAtLeast(u.distanceAlongMeters.roundToInt()),
                    drivingMinutes = ((System.currentTimeMillis() - startedAt) / 60_000).toInt(),
                    reportsMade = trip.reportsMade,
                )
            _state.update { it.copy(arrived = true) }
        }

        private fun reroute(
            from: GeoPoint,
            heading: Double?,
            force: Boolean = false,
        ) {
            val now = System.currentTimeMillis()
            val destination = trip.destination ?: return
            if (rerouting || (!force && now - lastReroute < 10_000)) return
            rerouting = true
            lastReroute = now
            viewModelScope.launch {
                try {
                    val options = current.value.routeOptions.copy(via = trip.stops.value)
                    val route = router.route(from, destination, options, heading)
                    trip.route = route
                    _state.update { it.copy(toast = ToastMessage("Nieuwe route berekend")) }
                    follow(route)
                } catch (e: ServiceException) {
                    _state.update { it.copy(toast = ToastMessage("Nieuwe route lukt niet: ${e.message}")) }
                } finally {
                    rerouting = false
                }
            }
        }

        fun reported(type: ReportType) {
            trip.reportsMade++
            toast(ToastMessage("${type.label} gemeld. Bedankt!", undoLabel = "Ongedaan maken"))
        }

        fun undoReport() {
            trip.reportsMade = (trip.reportsMade - 1).coerceAtLeast(0)
            toast(ToastMessage("Melding ingetrokken"))
        }

        fun toast(message: ToastMessage?) = _state.update { it.copy(toast = message) }

        override fun onCleared() {
            speaker.stop()
            foreground.stop()
            // Stopped before arriving: offer to resume from the start screen.
            if (!_state.value.arrived) trip.markUnfinished(trip.destination)
            trip.clearStops(notify = false)
        }

        /** "300 m · Sla rechtsaf de Domstraat op", with the arrival below. */
        private fun notice(
            u: NavigationUpdate,
            route: Route,
        ): TripNotice {
            val action =
                route.maneuvers.getOrNull(u.maneuverIndex)?.let {
                    if (it.maneuver == Maneuver.ARRIVE) {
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

        private companion object {
            val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        }
    }

/**
 * Wide view on the motorway, closer in town, and zoomed in on the junction just before a turn so the
 * lanes and the exit are easy to see.
 */
internal fun followZoom(onMotorway: Boolean, toManeuver: Double, maneuver: Maneuver): Double {
    val base = if (onMotorway) 15.3 else 16.6
    val turnAhead = maneuver != Maneuver.STRAIGHT && maneuver != Maneuver.ARRIVE
    val near = if (onMotorway) 800.0 else 250.0
    return if (turnAhead && toManeuver < near) base + 0.8 else base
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
    onArrived: () -> Unit,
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
    LaunchedEffect(live.arrived) { if (live.arrived) onArrived() }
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
                            zoom =
                                followZoom(
                                    nav.onMotorway,
                                    update.distanceToManeuverMeters,
                                    nav.instruction.maneuver,
                                ),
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
                    viewModel.reported(type)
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
                onUndoToast = viewModel::undoReport,
            ),
    )
}
