package app.brumi.car

import androidx.car.app.model.CarColor
import androidx.car.app.model.DateTimeWithZone
import androidx.car.app.model.Distance
import androidx.car.app.navigation.model.Lane
import androidx.car.app.navigation.model.LaneDirection
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import app.brumi.core.model.EtaInfo
import app.brumi.core.model.Instruction
import app.brumi.core.model.Maneuver
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import androidx.car.app.navigation.model.Maneuver as CarManeuver
import app.brumi.core.model.Lane as BrumiLane
import app.brumi.core.model.LaneDirection as BrumiLaneDirection

/** Translates the trip into Android Auto's navigation model (also used for the instrument cluster). */
internal object CarGuidance {
    fun maneuverType(m: Maneuver): Int =
        when (m) {
            Maneuver.STRAIGHT -> CarManeuver.TYPE_STRAIGHT
            Maneuver.SLIGHT_LEFT -> CarManeuver.TYPE_TURN_SLIGHT_LEFT
            Maneuver.SLIGHT_RIGHT -> CarManeuver.TYPE_TURN_SLIGHT_RIGHT
            Maneuver.LEFT -> CarManeuver.TYPE_TURN_NORMAL_LEFT
            Maneuver.RIGHT -> CarManeuver.TYPE_TURN_NORMAL_RIGHT
            Maneuver.SHARP_LEFT -> CarManeuver.TYPE_TURN_SHARP_LEFT
            Maneuver.SHARP_RIGHT -> CarManeuver.TYPE_TURN_SHARP_RIGHT
            Maneuver.U_TURN -> CarManeuver.TYPE_U_TURN_LEFT
            Maneuver.EXIT_LEFT -> CarManeuver.TYPE_OFF_RAMP_NORMAL_LEFT
            Maneuver.EXIT_RIGHT -> CarManeuver.TYPE_OFF_RAMP_NORMAL_RIGHT
            // Right-hand traffic: roundabouts run counter-clockwise.
            Maneuver.ROUNDABOUT -> CarManeuver.TYPE_ROUNDABOUT_ENTER_CCW
            Maneuver.ARRIVE -> CarManeuver.TYPE_DESTINATION
            Maneuver.WAYPOINT -> CarManeuver.TYPE_DESTINATION
        }

    /** "A12 richting Utrecht", or "Afrit 16 · A10". */
    fun cue(i: Instruction): String =
        listOfNotNull(
            i.exitNumber?.let { "Afrit $it" }?.takeUnless { i.road.contains(it) },
            i.roundaboutExit?.let { "${it}e afslag" },
            i.road.ifBlank { null },
            i.towards?.let { "richting $it" },
        ).joinToString(" · ").ifEmpty { "Rechtdoor" }

    fun step(
        i: Instruction,
        icons: CarIcons,
        lanes: List<BrumiLane> = emptyList(),
    ): Step {
        val exit = i.roundaboutExit
        val maneuver =
            if (i.maneuver == Maneuver.ROUNDABOUT && exit != null) {
                CarManeuver.Builder(CarManeuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW).setRoundaboutExitNumber(exit)
            } else {
                CarManeuver.Builder(maneuverType(i.maneuver))
            }
        icons.glyph(i.maneuver.iconKey)?.let(maneuver::setIcon)
        val step =
            Step
                .Builder(cue(i))
                .setManeuver(maneuver.build())
        if (i.road.isNotBlank()) step.setRoad(i.road)
        if (lanes.isNotEmpty()) {
            lanes.forEach { lane ->
                val b = Lane.Builder()
                lane.directions.forEach { b.addDirection(LaneDirection.create(laneShape(it), lane.recommended)) }
                step.addLane(b.build())
            }
            step.setLanesImage(icons.lanes(lanes))
        }
        return step.build()
    }

    /** The next step after the current one ("daarna"), when it follows soon. */
    fun thenStep(
        i: Instruction,
        icons: CarIcons,
    ): Step? {
        val then = i.thenManeuver ?: return null
        val maneuver = CarManeuver.Builder(maneuverType(then))
        icons.glyph(then.iconKey)?.let(maneuver::setIcon)
        return Step
            .Builder(i.thenRoad ?: "")
            .setManeuver(maneuver.build())
            .build()
    }

    private fun laneShape(d: BrumiLaneDirection): Int =
        when (d) {
            BrumiLaneDirection.LEFT -> LaneDirection.SHAPE_NORMAL_LEFT
            BrumiLaneDirection.SLIGHT_LEFT -> LaneDirection.SHAPE_SLIGHT_LEFT
            BrumiLaneDirection.THROUGH -> LaneDirection.SHAPE_STRAIGHT
            BrumiLaneDirection.SLIGHT_RIGHT -> LaneDirection.SHAPE_SLIGHT_RIGHT
            BrumiLaneDirection.RIGHT -> LaneDirection.SHAPE_NORMAL_RIGHT
        }

    /** Metres below a kilometre, otherwise kilometres with one decimal under 10 km. */
    fun distance(meters: Int): Distance =
        when {
            meters < 1_000 -> Distance.create(((meters + 5) / 10 * 10).toDouble(), Distance.UNIT_METERS)
            meters < 10_000 -> Distance.create(Math.round(meters / 100.0) / 10.0, Distance.UNIT_KILOMETERS_P1)
            else -> Distance.create(Math.round(meters / 1_000.0).toDouble(), Distance.UNIT_KILOMETERS)
        }

    fun estimate(eta: EtaInfo): TravelEstimate {
        val arrival =
            runCatching { LocalTime.parse(eta.arrivalTime) }
                .getOrNull()
                ?.let { t ->
                    var at = ZonedDateTime.of(LocalDate.now(), t, ZoneId.systemDefault())
                    if (at.isBefore(ZonedDateTime.now().minusMinutes(1))) at = at.plusDays(1)
                    at
                } ?: ZonedDateTime.now().plusMinutes(eta.remainingMinutes.toLong())
        return TravelEstimate
            .Builder(distance(eta.remainingMeters), DateTimeWithZone.create(arrival))
            .setRemainingTimeSeconds(eta.remainingMinutes * 60L)
            .setRemainingTimeColor(if (eta.delayMinutes >= DELAY_RED) CarColor.RED else CarColor.GREEN)
            .build()
    }

    private const val DELAY_RED = 5
}
