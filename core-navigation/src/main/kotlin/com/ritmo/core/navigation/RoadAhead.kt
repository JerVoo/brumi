package com.ritmo.core.navigation

import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Hazard
import com.ritmo.core.model.MatrixAspect
import com.ritmo.core.model.MatrixBoardInfo
import com.ritmo.core.model.RoadReport
import com.ritmo.core.model.RouteReport
import com.ritmo.core.model.TrafficAlong

/** What the screen shows about the road ahead at one moment. */
data class AheadState(
    val hazard: Hazard? = null,
    /** Identifies [hazard], to announce each one only once. */
    val hazardId: String? = null,
    val matrixBoard: MatrixBoardInfo? = null,
    /** A driver report we just passed: ask whether it is still there. */
    val question: RoadReport? = null,
    val delayMinutes: Int = 0,
)

/**
 * Decides which reports, incidents, matrix signs and delays are relevant at the current position on the route.
 * This is behaviour, so it lives here and not in a theme; themes only draw the result.
 */
class RoadAhead(
    /** True where speed cameras and police may not be shown (Germany, StVO § 23 lid 1c). */
    private val enforcementRestricted: (GeoPoint) -> Boolean,
) {
    var reports: List<RouteReport> = emptyList()
    var traffic: TrafficAlong = TrafficAlong()

    /** Reports placed by this device (no question about those) and reports already answered. */
    val own = mutableSetOf<String>()
    val answered = mutableSetOf<String>()

    fun at(alongMeters: Double, onMotorway: Boolean, askConfirmation: Boolean): AheadState {
        val reach = if (onMotorway) MOTORWAY_REACH else TOWN_REACH
        val visibleReports =
            reports.filterNot { it.report.type.isEnforcement && enforcementRestricted(it.report.point) }

        val reportAhead =
            visibleReports
                .filter { it.alongMeters - alongMeters in 0.0..reach }
                .minByOrNull { it.alongMeters }
                ?.let { r ->
                    Triple(
                        r.alongMeters,
                        r.report.id,
                        Hazard(r.report.type, label(r.report), (r.alongMeters - alongMeters).toInt()),
                    )
                }
        val eventAhead =
            traffic.events
                .filter { it.alongMeters - alongMeters in 0.0..reach }
                .minByOrNull { it.alongMeters }
                ?.let { e ->
                    Triple(e.alongMeters, e.id, Hazard(e.type, e.description, (e.alongMeters - alongMeters).toInt()))
                }
        val nearest = listOfNotNull(reportAhead, eventAhead).minByOrNull { it.first }

        val portal =
            traffic.portals
                .filter { it.alongMeters - alongMeters in -PORTAL_PASSED..PORTAL_REACH }
                .minByOrNull { it.alongMeters }
        val board = portal?.let { MatrixBoardInfo(it.aspects, advice(it.aspects)) }

        val question =
            if (!askConfirmation) {
                null
            } else {
                visibleReports
                    .filter { alongMeters - it.alongMeters in QUESTION_FROM..QUESTION_TO }
                    .map { it.report }
                    .firstOrNull { it.fromDriver && it.id !in own && it.id !in answered }
            }

        return AheadState(
            hazard = nearest?.third,
            hazardId = nearest?.second,
            matrixBoard = board,
            question = question,
            delayMinutes = (traffic.delayAhead(alongMeters) + 30) / 60,
        )
    }

    companion object {
        const val MOTORWAY_REACH = 2_000.0
        const val TOWN_REACH = 800.0
        const val PORTAL_REACH = 1_200.0
        const val PORTAL_PASSED = 20.0
        const val QUESTION_FROM = 40.0
        const val QUESTION_TO = 300.0

        fun label(r: RoadReport): String = r.subtype?.let { "${r.type.label} · $it" } ?: r.type.label

        /** A short line under the matrix board: what the driver should do. */
        fun advice(aspects: List<MatrixAspect>): String? {
            val closed = aspects.withIndex().filter { it.value == MatrixAspect.LaneClosed }.map { it.index }
            val limit = aspects.filterIsInstance<MatrixAspect.SpeedLimit>().minOfOrNull { it.kmh }
            val side =
                when {
                    closed.isEmpty() -> null
                    closed.all { it == aspects.lastIndex || it > aspects.size / 2 } -> "Rechterrijstrook dicht"
                    closed.all { it == 0 || it < aspects.size / 2 } -> "Linkerrijstrook dicht"
                    else -> "Rijstrook dicht"
                }
            val move =
                when {
                    MatrixAspect.MoveLeft in aspects -> "voeg links in"
                    MatrixAspect.MoveRight in aspects -> "voeg rechts in"
                    else -> null
                }
            return listOfNotNull(
                side,
                move?.let {
                    if (side ==
                        null
                    ) {
                        it.replaceFirstChar(Char::uppercase)
                    } else {
                        it
                    }
                },
                limit?.let { "max $it" },
            ).joinToString(" · ")
                .ifEmpty { null }
        }
    }
}
