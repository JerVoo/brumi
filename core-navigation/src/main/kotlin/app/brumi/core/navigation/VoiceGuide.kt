package app.brumi.core.navigation

import app.brumi.core.model.Maneuver
import app.brumi.core.model.Route
import app.brumi.core.model.RouteManeuver
import kotlin.math.max

/**
 * Decides when to speak and what to say, in Dutch. Each maneuver gets at most three prompts: early
 * (about 1 km in town, 2 km on the motorway), near (200 m / 500 m) and now (a few seconds before the
 * turn). Prompts that were overtaken are skipped, so a short leg gets only the last one.
 * Pure Kotlin: the app hands the text to the platform text-to-speech.
 */
class VoiceGuide(
    private val route: Route,
) {
    private var maneuver = -1
    private var stage = Stage.NONE
    private var started = false
    private var arrived = false

    /** A maneuver already announced as "en daarna ..." only gets its final "now" prompt. */
    private var chained = -1

    private enum class Stage { NONE, EARLY, NEAR, NOW }

    /** Returns the sentence to speak for this update, or null when nothing new has to be said. */
    fun next(update: NavigationUpdate): String? {
        if (update.arrived) {
            if (arrived) return null
            arrived = true
            return "Je hebt je bestemming bereikt."
        }
        val index = update.maneuverIndex
        val m = route.maneuvers.getOrNull(index) ?: return null
        if (index != maneuver) {
            maneuver = index
            stage = if (index == chained) Stage.NEAR else Stage.NONE
        }
        val d = update.distanceToManeuverMeters
        val wanted = stageFor(m, d, update.speedMps)
        if (!started) {
            // First prompt: always say what comes next, with the distance unless it is right here.
            started = true
            stage = if (wanted == Stage.NONE) Stage.EARLY else wanted
            return "Volg de route. " + say(m, index, d, stage)
        }
        if (wanted <= stage) return null
        stage = wanted
        return say(m, index, d, wanted)
    }

    private fun stageFor(
        m: RouteManeuver,
        d: Double,
        speedMps: Double,
    ): Stage {
        val motorway = m.onMotorway || m.maneuver == Maneuver.EXIT_LEFT || m.maneuver == Maneuver.EXIT_RIGHT
        val now = max(NOW_MIN_METERS, speedMps * NOW_SECONDS)
        val near = if (motorway) NEAR_MOTORWAY else NEAR_TOWN
        val early = if (motorway) EARLY_MOTORWAY else EARLY_TOWN
        return when {
            d <= now -> Stage.NOW
            d <= near -> Stage.NEAR
            d <= early && d > near * 2 -> Stage.EARLY
            else -> Stage.NONE
        }
    }

    private fun say(
        m: RouteManeuver,
        index: Int,
        d: Double,
        stage: Stage,
    ): String {
        val main = phrase(m, d, withDistance = stage != Stage.NOW)
        val after = route.maneuvers.getOrNull(index + 1)
        val chain =
            stage != Stage.EARLY &&
                after != null &&
                m.maneuver != Maneuver.ARRIVE &&
                m.lengthMeters <= CHAIN_METERS
        if (chain) chained = index + 1
        return if (chain) "$main, en daarna ${action(after)}." else "$main."
    }

    private fun phrase(
        m: RouteManeuver,
        d: Double,
        withDistance: Boolean,
    ): String {
        val prefix = if (withDistance) "Over ${distance(d)}, " else ""
        val text =
            when {
                m.maneuver == Maneuver.ARRIVE && !withDistance -> "je bestemming ligt voor je"
                withDistance -> action(m)
                else -> nowPhrase(action(m))
            }
        return (prefix + text).replaceFirstChar { it.uppercase() }
    }

    /** "Sla rechtsaf" becomes "Sla nu rechtsaf". */
    private fun nowPhrase(text: String): String {
        val space = text.indexOf(' ')
        return if (space > 0) text.substring(0, space) + " nu" + text.substring(space) else text
    }

    companion object {
        const val NOW_SECONDS = 6.0
        const val NOW_MIN_METERS = 40.0
        const val NEAR_TOWN = 200.0
        const val NEAR_MOTORWAY = 600.0
        const val EARLY_TOWN = 1_000.0
        const val EARLY_MOTORWAY = 2_000.0
        const val CHAIN_METERS = 150.0

        /** The action in words; [withNames] false leaves out road and direction (for short list titles). */
        fun action(
            m: RouteManeuver,
            withNames: Boolean = true,
        ): String {
            val road = m.road.takeIf { withNames && it.isNotBlank() && !it.startsWith("Afrit") }
            val towards = m.towards?.takeIf { withNames && it.isNotBlank() }
            val onto = road?.let { " naar $it" } ?: ""
            if (m.entersMotorway) return motorwayEntry(m.maneuver, road, towards)
            return when (m.maneuver) {
                Maneuver.STRAIGHT -> "ga rechtdoor" + (road?.let { " op $it" } ?: "")
                Maneuver.SLIGHT_LEFT -> "houd links aan" + (towards?.let { " richting $it" } ?: "")
                Maneuver.SLIGHT_RIGHT -> "houd rechts aan" + (towards?.let { " richting $it" } ?: "")
                Maneuver.LEFT -> "sla linksaf$onto"
                Maneuver.RIGHT -> "sla rechtsaf$onto"
                Maneuver.SHARP_LEFT -> "sla scherp linksaf"
                Maneuver.SHARP_RIGHT -> "sla scherp rechtsaf"
                Maneuver.U_TURN -> "keer om"
                Maneuver.EXIT_LEFT, Maneuver.EXIT_RIGHT ->
                    "neem afrit" + (m.exitNumber?.let { " $it" } ?: "") + (towards?.let { " richting $it" } ?: "")
                Maneuver.ROUNDABOUT ->
                    m.exitNumber?.toIntOrNull()?.let { "neem op de rotonde de ${ordinal(it)} afslag" }
                        ?: "ga de rotonde op"
                Maneuver.ARRIVE -> "bereik je je bestemming"
                Maneuver.WAYPOINT -> "bereik je je tussenstop"
            }
        }

        /** "sla rechtsaf de A28 richting Assen / Groningen op", or "neem de oprit rechts" without a road. */
        private fun motorwayEntry(
            maneuver: Maneuver,
            road: String?,
            towards: String?,
        ): String {
            val toward = towards?.let { " richting $it" } ?: ""
            val side =
                when (maneuver) {
                    Maneuver.LEFT, Maneuver.SLIGHT_LEFT, Maneuver.SHARP_LEFT -> "links"
                    Maneuver.RIGHT, Maneuver.SLIGHT_RIGHT, Maneuver.SHARP_RIGHT -> "rechts"
                    else -> null
                }
            return when {
                road == null -> "neem de oprit" + (side?.let { " $it" } ?: "") + toward
                side == null -> "rijd de $road$toward op"
                else -> "sla ${side}af de $road$toward op"
            }
        }

        private fun ordinal(n: Int) =
            listOf("eerste", "tweede", "derde", "vierde", "vijfde", "zesde").getOrElse(n - 1) { "${n}e" }

        /** Spoken distance: "300 meter", "1 kilometer", "1,5 kilometer". */
        fun distance(m: Double): String {
            val r = NavigationEngine.roundDistance(m)
            return when {
                r < 1_000 -> "${max(r, 10)} meter"
                r % 1_000 == 0 -> "${r / 1_000} kilometer"
                else -> "${r / 1_000},${(r / 100) % 10} kilometer"
            }
        }
    }
}
