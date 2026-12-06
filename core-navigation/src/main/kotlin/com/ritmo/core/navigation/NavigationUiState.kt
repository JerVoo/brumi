package com.ritmo.core.navigation

import com.ritmo.core.model.EtaInfo
import com.ritmo.core.model.Hazard
import com.ritmo.core.model.Instruction
import com.ritmo.core.model.Lane
import com.ritmo.core.model.LaneDirection
import com.ritmo.core.model.Maneuver
import com.ritmo.core.model.MatrixAspect
import com.ritmo.core.model.MatrixBoardInfo
import com.ritmo.core.model.ReportType
import com.ritmo.core.model.RerouteOffer
import com.ritmo.core.model.SpeedInfo

/**
 * Everything the navigation screen shows. The navigation layer decides what is visible
 * (for example [showLargeInstruction] or [lanes]); themes only decide how it looks.
 * Shared by the phone and Android Auto.
 */
data class NavigationUiState(
    val destinationName: String,
    val instruction: Instruction,
    /** Show the large instruction at the top (an action is coming up). Otherwise only the compact one. */
    val showLargeInstruction: Boolean,
    /** Lanes to show, only when an action is needed. Empty means: no lane guidance. */
    val lanes: List<Lane>,
    val speed: SpeedInfo,
    val eta: EtaInfo,
    val matrixBoard: MatrixBoardInfo? = null,
    val hazardAhead: Hazard? = null,
    val reroute: RerouteOffer? = null,
    /** Short description of the demo step, shown only in debug builds. */
    val demoLabel: String? = null,
)

/**
 * Fixed sample states that walk through the situations from the phone prototype.
 * Used in phase 1 to build and test the screens before the navigation engine exists (phase 5).
 */
object DemoNavigation {
    private val eta = EtaInfo(remainingMinutes = 18, remainingMeters = 21_400, arrivalTime = "08:42")

    val steps: List<NavigationUiState> =
        listOf(
            NavigationUiState(
                destinationName = "Werk",
                instruction = Instruction(Maneuver.STRAIGHT, 3_900, "A12", towards = "Utrecht"),
                showLargeInstruction = false,
                lanes = emptyList(),
                speed = SpeedInfo(limitKmh = 100, currentKmh = 98),
                eta = eta,
                demoLabel = "Snelweg, vrij rijden",
            ),
            NavigationUiState(
                destinationName = "Werk",
                instruction = Instruction(Maneuver.STRAIGHT, 3_100, "A12", towards = "Utrecht"),
                showLargeInstruction = false,
                lanes = emptyList(),
                speed = SpeedInfo(limitKmh = 70, currentKmh = 74),
                eta = eta.copy(remainingMinutes = 17, remainingMeters = 20_600),
                matrixBoard =
                    MatrixBoardInfo(
                        aspects =
                            listOf(
                                MatrixAspect.SpeedLimit(70),
                                MatrixAspect.SpeedLimit(70),
                                MatrixAspect.MoveLeft,
                                MatrixAspect.LaneClosed,
                            ),
                        advice = "Rechterrijstrook dicht",
                    ),
                demoLabel = "Matrixborden",
            ),
            NavigationUiState(
                destinationName = "Werk",
                instruction = Instruction(Maneuver.STRAIGHT, 1_900, "A12", towards = "Utrecht"),
                showLargeInstruction = false,
                lanes = emptyList(),
                speed = SpeedInfo(limitKmh = 100, currentKmh = 96),
                eta = eta.copy(remainingMinutes = 16, remainingMeters = 19_100, delayMinutes = 6),
                hazardAhead = Hazard(ReportType.SPEED_CAMERA, "Flitser", 1_100),
                reroute =
                    RerouteOffer(
                        savedMinutes = 4,
                        reason = "File op de A12 na afrit 16 (+6 min)",
                        viaRoad = "N228",
                    ),
                demoLabel = "Flitser en omleidingsadvies",
            ),
            NavigationUiState(
                destinationName = "Werk",
                instruction =
                    Instruction(
                        Maneuver.EXIT_RIGHT,
                        600,
                        "Houten",
                        exitNumber = "16",
                        thenManeuver = Maneuver.RIGHT,
                    ),
                showLargeInstruction = true,
                lanes =
                    listOf(
                        Lane(listOf(LaneDirection.THROUGH), recommended = false),
                        Lane(listOf(LaneDirection.THROUGH), recommended = false),
                        Lane(listOf(LaneDirection.THROUGH, LaneDirection.SLIGHT_RIGHT), recommended = true),
                        Lane(listOf(LaneDirection.SLIGHT_RIGHT), recommended = true),
                    ),
                speed = SpeedInfo(limitKmh = 100, currentKmh = 92),
                eta = eta.copy(remainingMinutes = 12, remainingMeters = 9_800, delayMinutes = 2),
                demoLabel = "Afrit met rijstroken",
            ),
            NavigationUiState(
                destinationName = "Werk",
                instruction = Instruction(Maneuver.ROUNDABOUT, 250, "Rondweg", towards = "Centrum"),
                showLargeInstruction = true,
                lanes = emptyList(),
                speed = SpeedInfo(limitKmh = 50, currentKmh = 41),
                eta = eta.copy(remainingMinutes = 4, remainingMeters = 2_100),
                demoLabel = "Rotonde in de stad",
            ),
        )
}
