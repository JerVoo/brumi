package app.brumi.core.model

import kotlin.math.roundToInt

/** Dutch display formatting for distances, durations and instructions. */
object Format {
    /** 40 m, 600 m, 1,2 km, 14 km. Rounds like navigation apps do: 10 m steps below 1 km. */
    fun distance(meters: Int): String =
        when {
            meters < 1000 -> "${(meters / 10.0).roundToInt() * 10} m"
            meters < 10_000 -> {
                val tenths = (meters / 100.0).roundToInt()
                "${tenths / 10},${tenths % 10} km"
            }
            else -> "${(meters / 1000.0).roundToInt()} km"
        }

    fun minutes(minutes: Int): String = if (minutes < 60) "$minutes min" else "${minutes / 60} u ${minutes % 60} min"

    /** Short word for a manoeuvre: "links", "rechts", "afrit". */
    fun maneuverWord(maneuver: Maneuver): String =
        when (maneuver) {
            Maneuver.STRAIGHT -> "rechtdoor"
            Maneuver.SLIGHT_LEFT -> "flauw links"
            Maneuver.SLIGHT_RIGHT -> "flauw rechts"
            Maneuver.LEFT -> "links"
            Maneuver.RIGHT -> "rechts"
            Maneuver.SHARP_LEFT -> "scherp links"
            Maneuver.SHARP_RIGHT -> "scherp rechts"
            Maneuver.U_TURN -> "keren"
            Maneuver.EXIT_LEFT, Maneuver.EXIT_RIGHT -> "afrit"
            Maneuver.ROUNDABOUT -> "rotonde"
            Maneuver.ARRIVE -> "bestemming"
            Maneuver.WAYPOINT -> "tussenstop"
        }

    /** Main line under the distance: "Afrit 16 · Houten", "2e afslag · Stationsweg" or "Stationsweg". */
    fun roadLine(instruction: Instruction): String =
        instruction.exitNumber?.let { "Afrit $it · ${instruction.road}" }
            ?: instruction.roundaboutExit?.let { n ->
                listOf("${n}e afslag", instruction.road).filter { it.isNotBlank() }.joinToString(" · ")
            }
            ?: instruction.road

    /** "Daarna rechts · N201", or null when nothing follows. */
    fun thenLine(instruction: Instruction): String? {
        val then = instruction.thenManeuver ?: return instruction.towards?.let { "Richting $it" }
        val word = maneuverWord(then)
        return listOfNotNull("Daarna $word", instruction.thenRoad).joinToString(" · ")
    }

    /** "Flitser over 400 m". */
    fun hazardLine(hazard: Hazard): String = "${hazard.label} over ${distance(hazard.distanceMeters)}"
}
