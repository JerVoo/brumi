package app.brumi.core.navigation

import app.brumi.core.model.Maneuver
import app.brumi.core.model.Route
import app.brumi.core.model.RouteManeuver
import kotlin.math.max

/**
 * Decides when to speak and what to say, in Dutch. Off the motorway the moments follow the speed, so a prompt
 * comes when it helps: "now" a few seconds before the turn, a prompt about 12 seconds before it (170 m at 50 km/h,
 * 270 m at 80 km/h) and, only at 65 km/h or more, an early one about 30 seconds before (670 m at 80 km/h). In town
 * there is no "over 900 meter" for a turn that is a minute away. On the motorway: at 5 km (only after a long
 * stretch without any), 2 km, 1 km and 300 m, which is the last. Prompts that were overtaken are skipped; a maneuver that
 * follows soon after the previous one is first announced at its real distance.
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

    private enum class Stage { NONE, FAR, EARLY, MID, NEAR, NOW }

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
        val wanted = stageFor(m, index, d, update.speedMps)
        if (!started) {
            // First prompt: always say what comes next, with the distance unless it is right here.
            started = true
            // The opening prompt replaces an early one that would follow right after it; on the motorway the
            // 5 km one still follows.
            stage =
                if (wanted != Stage.NONE) {
                    wanted
                } else if (motorway(m, index) || d > earlyMeters(update.speedMps) * OPENING_SHARE) {
                    Stage.NONE
                } else {
                    Stage.EARLY
                }
            return "Volg de route. " + say(m, index, d, stage)
        }
        if (wanted <= stage) return null
        stage = wanted
        return say(m, index, d, wanted)
    }

    private fun stageFor(
        m: RouteManeuver,
        index: Int,
        d: Double,
        speedMps: Double,
    ): Stage {
        if (motorway(m, index)) {
            return when {
                d <= NEAR_MOTORWAY -> Stage.NEAR
                d <= MID_MOTORWAY && d > NEAR_MOTORWAY * GAP -> Stage.MID
                d <= EARLY_MOTORWAY && d > MID_MOTORWAY * GAP -> Stage.EARLY
                d <= FAR_MOTORWAY && d > EARLY_MOTORWAY * GAP -> Stage.FAR
                else -> Stage.NONE
            }
        }
        val now = max(NOW_MIN_METERS, speedMps * NOW_SECONDS)
        // Standing at a light or just setting off still counts as town speed.
        val v = max(speedMps, TOWN_MPS)
        val near = (v * NEAR_SECONDS).coerceIn(NEAR_MIN_METERS, NEAR_MAX_METERS)
        val early = earlyMeters(speedMps)
        return when {
            d <= now -> Stage.NOW
            d <= near -> Stage.NEAR
            d <= early && d > near * 2 -> Stage.EARLY
            else -> Stage.NONE
        }
    }

    /** Distance of the early prompt off the motorway; 0 in town, where there is none. */
    private fun earlyMeters(speedMps: Double): Double {
        val v = max(speedMps, TOWN_MPS)
        return if (v >= EARLY_FROM_MPS) (v * EARLY_SECONDS).coerceIn(EARLY_MIN_METERS, EARLY_MAX_METERS) else 0.0
    }

    /** Driving on the motorway towards [m], or taking an exit: the motorway distances apply. */
    private fun motorway(
        m: RouteManeuver,
        index: Int,
    ): Boolean =
        m.maneuver == Maneuver.EXIT_LEFT ||
            m.maneuver == Maneuver.EXIT_RIGHT ||
            route.maneuvers.getOrNull(index - 1)?.onMotorway == true

    private fun say(
        m: RouteManeuver,
        index: Int,
        d: Double,
        stage: Stage,
    ): String {
        // A motorway prompt at its own mark says the round distance ("over 1 kilometer", not "990 meter").
        val mark =
            when (stage) {
                Stage.FAR -> FAR_MOTORWAY
                Stage.EARLY -> EARLY_MOTORWAY
                Stage.MID -> MID_MOTORWAY
                Stage.NEAR -> NEAR_MOTORWAY
                else -> null
            }?.takeIf { motorway(m, index) && d >= it * MARK_SHARE }
        val main = phrase(m, mark ?: d, withDistance = stage != Stage.NOW)
        val after = route.maneuvers.getOrNull(index + 1)
        val chain =
            stage >= Stage.NEAR &&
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

        /** Off the motorway: the prompt before the turn, in seconds of driving, within these distances. */
        const val NEAR_SECONDS = 12.0
        const val NEAR_MIN_METERS = 120.0
        const val NEAR_MAX_METERS = 300.0

        /** The early prompt only from this speed (65 km/h): outside town, where a turn comes up fast. */
        const val EARLY_FROM_MPS = 65 / 3.6
        const val EARLY_SECONDS = 30.0
        const val EARLY_MIN_METERS = 500.0
        const val EARLY_MAX_METERS = 1_000.0

        /** An opening prompt this much further away than the early mark leaves the early prompt to follow. */
        const val OPENING_SHARE = 1.5

        /** The lowest speed the moments are worked out for (50 km/h). */
        const val TOWN_MPS = 50 / 3.6
        const val NEAR_MOTORWAY = 300.0
        const val MID_MOTORWAY = 1_000.0
        const val EARLY_MOTORWAY = 2_000.0
        const val FAR_MOTORWAY = 5_000.0

        /** A motorway prompt only when the next one is still well away ([GAP] times its distance). */
        const val GAP = 1.3

        /** Within this share of a motorway mark, the prompt says the mark itself. */
        const val MARK_SHARE = 0.9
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
                Maneuver.SLIGHT_LEFT -> "houd links aan" + (towards?.let { " richting $it" } ?: onto)
                Maneuver.SLIGHT_RIGHT -> "houd rechts aan" + (towards?.let { " richting $it" } ?: onto)
                Maneuver.LEFT -> "sla linksaf$onto"
                Maneuver.RIGHT -> "sla rechtsaf$onto"
                Maneuver.SHARP_LEFT -> "sla scherp linksaf"
                Maneuver.SHARP_RIGHT -> "sla scherp rechtsaf"
                Maneuver.U_TURN -> "keer om"
                Maneuver.EXIT_LEFT, Maneuver.EXIT_RIGHT ->
                    "neem afrit" + (m.exitNumber?.let { " $it" } ?: "") + (towards?.let { " richting $it" } ?: "")
                Maneuver.ROUNDABOUT ->
                    m.roundaboutExit?.let { "neem op de rotonde de ${ordinal(it)} afslag$onto" }
                        ?: "ga de rotonde op$onto"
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
