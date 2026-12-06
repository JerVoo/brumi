package com.ritmo.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ritmo.core.map.PlaceholderMap
import com.ritmo.core.map.PlaceholderScene
import com.ritmo.core.model.ReportType
import com.ritmo.core.model.ToastMessage
import com.ritmo.core.navigation.DemoNavigation
import com.ritmo.core.navigation.NavigationUiState
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.slots.ActionButtonParams
import com.ritmo.core.theme.slots.CurrentSpeedParams
import com.ritmo.core.theme.slots.EtaCardParams
import com.ritmo.core.theme.slots.InstructionParams
import com.ritmo.core.theme.slots.LaneGuidanceParams
import com.ritmo.core.theme.slots.MatrixBoardParams
import com.ritmo.core.theme.slots.ReportTooltipParams
import com.ritmo.core.theme.slots.RerouteAdviceParams
import com.ritmo.core.theme.slots.SpeedSignParams
import com.ritmo.core.theme.slots.ToastParams
import com.ritmo.core.theme.slots.VehicleParams
import com.ritmo.ui.components.isLandscape
import kotlinx.coroutines.delay

/** Screen-only state on top of the navigation state: overlays and toasts. */
data class NavigationScreenState(
    val nav: NavigationUiState,
    val spokenInstructions: Boolean,
    val showTraffic: Boolean,
    val instructionExpanded: Boolean = false,
    val reportOpen: Boolean = false,
    val toast: ToastMessage? = null,
    val showDemoControls: Boolean = false,
)

data class NavigationActions(
    val onToggleInstruction: () -> Unit = {},
    val onReport: () -> Unit = {},
    val onReportType: (ReportType) -> Unit = {},
    val onCloseReport: () -> Unit = {},
    val onAddStop: () -> Unit = {},
    val onToggleSound: () -> Unit = {},
    val onOpenMenu: () -> Unit = {},
    val onEta: () -> Unit = {},
    val onAcceptReroute: () -> Unit = {},
    val onDismissReroute: () -> Unit = {},
    val onUndoToast: () -> Unit = {},
    val onNextDemoStep: () -> Unit = {},
)

/** Phase 1: plays the fixed demo states. The real navigation engine replaces this in phase 5. */
@Composable
fun NavigationRoute(
    destination: String,
    spokenInstructions: Boolean,
    showTraffic: Boolean,
    showDemoControls: Boolean,
    onToggleSound: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var reportOpen by rememberSaveable { mutableStateOf(false) }
    var rerouteDismissed by rememberSaveable { mutableStateOf(false) }
    var toast by remember { mutableStateOf<ToastMessage?>(ToastMessage("Route naar $destination gestart")) }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(3_500)
            toast = null
        }
    }
    val base = DemoNavigation.steps[step].let { it.copy(destinationName = destination) }
    val nav = if (rerouteDismissed) base.copy(reroute = null) else base
    NavigationScreen(
        state =
            NavigationScreenState(
                nav = nav,
                spokenInstructions = spokenInstructions,
                showTraffic = showTraffic,
                instructionExpanded = expanded,
                reportOpen = reportOpen,
                toast = toast,
                showDemoControls = showDemoControls,
            ),
        actions =
            NavigationActions(
                onToggleInstruction = { expanded = !expanded },
                onReport = { reportOpen = true },
                onReportType = { type ->
                    reportOpen = false
                    toast = ToastMessage("${type.label} gemeld. Bedankt!", undoLabel = "Ongedaan maken")
                },
                onCloseReport = { reportOpen = false },
                onAddStop = { toast = ToastMessage("Tussenstops komen in fase 4") },
                onToggleSound = {
                    onToggleSound()
                    toast =
                        ToastMessage(
                            if (spokenInstructions) "Gesproken instructies uit" else "Gesproken instructies aan",
                        )
                },
                onOpenMenu = onOpenMenu,
                onEta = { toast = ToastMessage("Route-overzicht komt in fase 4") },
                onAcceptReroute = {
                    rerouteDismissed = true
                    toast = ToastMessage("Snellere route gekozen")
                },
                onDismissReroute = { rerouteDismissed = true },
                onUndoToast = { toast = ToastMessage("Melding ingetrokken") },
                onNextDemoStep = {
                    step = (step + 1) % DemoNavigation.steps.size
                    expanded = false
                    rerouteDismissed = false
                },
            ),
    )
}

@Composable
fun NavigationScreen(state: NavigationScreenState, actions: NavigationActions) {
    val t = RitmoTheme.current
    val nav = state.nav
    val showLarge = nav.showLargeInstruction || state.instructionExpanded
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = isLandscape
        val scene = if (nav.instruction.road.startsWith("A")) PlaceholderScene.Motorway else PlaceholderScene.City
        PlaceholderMap(Modifier.fillMaxSize(), scene, showRoute = true, showTraffic = state.showTraffic, zoom = 1.2f)
        // Own vehicle. Moves up when a large block is shown at the bottom so it stays visible.
        val bottomBlock = nav.reroute != null || nav.lanes.isNotEmpty()
        Box(
            Modifier.fillMaxSize().padding(start = if (landscape) 380.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            t.slots.vehicle(
                VehicleParams(bearing = 0f, size = 56.dp),
                Modifier.offset(
                    y =
                        if (landscape) {
                            40.dp
                        } else if (bottomBlock) {
                            60.dp
                        } else {
                            140.dp
                        },
                ),
            )
            nav.hazardAhead?.let { hazard ->
                t.slots.reportTooltip(
                    ReportTooltipParams(hazard),
                    Modifier.offset(x = (-70).dp, y = if (landscape) (-60).dp else (-40).dp),
                )
            }
        }

        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
            val sideWidth = if (landscape) Modifier.width(360.dp) else Modifier.fillMaxWidth()
            // Top: large instruction and matrix signs.
            Column(
                Modifier.align(Alignment.TopStart).then(sideWidth),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showLarge) {
                    t.slots.instructionBanner(
                        InstructionParams(nav.instruction, onClick = actions.onToggleInstruction),
                        Modifier.fillMaxWidth(),
                    )
                }
                nav.matrixBoard?.let {
                    t.slots.matrixBoard(
                        MatrixBoardParams(it),
                        Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                if (state.showDemoControls) {
                    Text(
                        "Demo: ${nav.demoLabel.orEmpty()} · volgende stap",
                        style = t.typography.caption,
                        color = t.colors.onPanel,
                        modifier =
                            Modifier
                                .themedSurface(shape = t.shapes.controlShape, withEffect = false)
                                .clickable(role = Role.Button, onClick = actions.onNextDemoStep)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
            // Right: action buttons.
            Column(Modifier.align(Alignment.CenterEnd), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                t.slots.actionButton(
                    ActionButtonParams(null, "report", actions.onReport, contentDescription = "Melden"),
                    Modifier,
                )
                t.slots.actionButton(
                    ActionButtonParams(null, "pin_add", actions.onAddStop, contentDescription = "Tussenstop"),
                    Modifier,
                )
                t.slots.actionButton(
                    ActionButtonParams(
                        null,
                        if (state.spokenInstructions) "volume" else "volume_off",
                        actions.onToggleSound,
                        contentDescription = if (state.spokenInstructions) "Geluid uitzetten" else "Geluid aanzetten",
                    ),
                    Modifier,
                )
                t.slots.actionButton(
                    ActionButtonParams(null, "menu", actions.onOpenMenu, contentDescription = "Menu"),
                    Modifier,
                )
            }
            // Bottom: speed, compact instruction, lanes, then ETA or reroute advice.
            Column(
                Modifier
                    .align(
                        Alignment.BottomStart,
                    ).then(if (landscape) Modifier.width(360.dp) else Modifier.fillMaxWidth().padding(end = 64.dp)),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.toast?.let {
                    t.slots.toast(
                        ToastParams(it, onUndo = actions.onUndoToast),
                        Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    nav.speed.limitKmh?.let { t.slots.speedSign(SpeedSignParams(it), Modifier) }
                    t.slots.currentSpeed(CurrentSpeedParams(nav.speed), Modifier)
                    if (!showLarge) {
                        t.slots.instructionCompact(
                            InstructionParams(nav.instruction, onClick = actions.onToggleInstruction),
                            Modifier.weight(1f),
                        )
                    } else if (nav.lanes.isNotEmpty()) {
                        t.slots.laneGuidance(LaneGuidanceParams(nav.lanes), Modifier)
                    }
                }
                val reroute = nav.reroute
                if (reroute != null) {
                    t.slots.rerouteAdvice(
                        RerouteAdviceParams(reroute, actions.onAcceptReroute, actions.onDismissReroute),
                        Modifier.fillMaxWidth(),
                    )
                } else {
                    Box(Modifier.fillMaxWidth().themedSurface().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        t.slots.etaCard(EtaCardParams(nav.eta, onClick = actions.onEta), Modifier.fillMaxWidth())
                    }
                }
            }
        }

        if (state.reportOpen) {
            Box(Modifier.fillMaxSize().background(t.colors.scrim).clickable(onClick = actions.onCloseReport))
            ReportSheet(
                onReport = actions.onReportType,
                onClose = actions.onCloseReport,
                modifier =
                    Modifier
                        .align(
                            Alignment.BottomCenter,
                        ).then(if (landscape) Modifier.width(560.dp) else Modifier.fillMaxWidth()),
            )
        }
    }
}
