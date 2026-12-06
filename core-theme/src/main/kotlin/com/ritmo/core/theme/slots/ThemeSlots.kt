package com.ritmo.core.theme.slots

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ritmo.core.model.EtaInfo
import com.ritmo.core.model.Hazard
import com.ritmo.core.model.Instruction
import com.ritmo.core.model.Lane
import com.ritmo.core.model.MatrixBoardInfo
import com.ritmo.core.model.ReportType
import com.ritmo.core.model.RerouteOffer
import com.ritmo.core.model.SpeedInfo
import com.ritmo.core.model.ToastMessage

/** A replaceable drawing function for one component. Screens call slots; themes may replace them. */
typealias Slot<P> = @Composable (params: P, modifier: Modifier) -> Unit

data class ReportTooltipParams(val hazard: Hazard, val pointsLeft: Boolean = false)

data class SpeedSignParams(val limitKmh: Int, val size: Dp = 58.dp)

data class CurrentSpeedParams(val speed: SpeedInfo)

data class InstructionParams(val instruction: Instruction, val onClick: (() -> Unit)? = null)

data class LaneGuidanceParams(val lanes: List<Lane>)

data class MatrixBoardParams(val board: MatrixBoardInfo)

data class EtaCardParams(val eta: EtaInfo, val onClick: (() -> Unit)? = null)

data class RerouteAdviceParams(val offer: RerouteOffer, val onAccept: () -> Unit, val onDismiss: () -> Unit)

data class ToastParams(val message: ToastMessage, val onUndo: (() -> Unit)? = null)

enum class ButtonEmphasis { Primary, Secondary, Danger }

/**
 * A button. With [label] null it is a square icon button (map buttons on the right).
 * [iconKey] refers to the theme's icon set.
 */
data class ActionButtonParams(
    val label: String?,
    val iconKey: String?,
    val onClick: () -> Unit,
    val emphasis: ButtonEmphasis = ButtonEmphasis.Secondary,
    val contentDescription: String? = label,
    val selected: Boolean = false,
)

data class ReportTileParams(val type: ReportType, val onClick: () -> Unit)

/** The own vehicle on the map. [bearing] in degrees, 0 is north/up. */
data class VehicleParams(val bearing: Float = 0f, val size: Dp = 48.dp)

/** All replaceable components, each with a default implementation. */
@Immutable
data class ThemeSlots(
    val reportTooltip: Slot<ReportTooltipParams> = DefaultSlots.reportTooltip,
    val speedSign: Slot<SpeedSignParams> = DefaultSlots.speedSign,
    val currentSpeed: Slot<CurrentSpeedParams> = DefaultSlots.currentSpeed,
    val instructionCompact: Slot<InstructionParams> = DefaultSlots.instructionCompact,
    val instructionBanner: Slot<InstructionParams> = DefaultSlots.instructionBanner,
    val laneGuidance: Slot<LaneGuidanceParams> = DefaultSlots.laneGuidance,
    val matrixBoard: Slot<MatrixBoardParams> = DefaultSlots.matrixBoard,
    val etaCard: Slot<EtaCardParams> = DefaultSlots.etaCard,
    val rerouteAdvice: Slot<RerouteAdviceParams> = DefaultSlots.rerouteAdvice,
    val toast: Slot<ToastParams> = DefaultSlots.toast,
    val actionButton: Slot<ActionButtonParams> = DefaultSlots.actionButton,
    val reportTile: Slot<ReportTileParams> = DefaultSlots.reportTile,
    val vehicle: Slot<VehicleParams> = DefaultSlots.vehicle,
) {
    companion object {
        /** Slot names as used in theme packages (`"slots": { "vehicle": "pixel" }`). */
        val NAMES =
            listOf(
                "reportTooltip",
                "speedSign",
                "currentSpeed",
                "instructionCompact",
                "instructionBanner",
                "laneGuidance",
                "matrixBoard",
                "etaCard",
                "rerouteAdvice",
                "toast",
                "actionButton",
                "reportTile",
                "vehicle",
            )
    }
}
