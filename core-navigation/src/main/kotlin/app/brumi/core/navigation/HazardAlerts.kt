package app.brumi.core.navigation

import app.brumi.core.model.Format
import app.brumi.core.model.Hazard
import app.brumi.core.model.ReportType
import app.brumi.core.model.SectionCheck
import app.brumi.core.model.WarningPrefs
import app.brumi.core.model.WarningSound

/** The sound of a warning on the way; each kind has its own, so the driver knows what it is without looking. */
enum class AlertSound {
    CAMERA,
    SECTION,

    /** The average speed in a section went over the limit. */
    SECTION_OVER,

    /** The end of an average speed check, driven to the end. */
    SECTION_END,
    POLICE,
    ACCIDENT,
    HAZARD,
    ROADWORK,
    JAM,
    CLOSED,

    /** Less urgent: bad road, a breakdown on the hard shoulder. */
    NOTICE,

    /** A matrix sign ahead shows another limit than the one that holds now, or its limit changed. */
    MATRIX,

    /** Driving faster than the limit (plus the margin). */
    OVERSPEED,
}

/** A sound, followed by [speech] when set. */
data class Alert(val sound: AlertSound, val speech: String? = null)

/**
 * Decides which warning sound and spoken line belong to the hazards ahead. Every hazard gets its own sound once;
 * serious ones get a spoken line as well. Speed cameras and average speed checks are always spoken, with the
 * limit and, at a camera when the driver is too fast, a remark about that. Inside a section a tone sounds when the average
 * speed goes over the limit. Germany needs nothing here: [RoadAhead] never gives enforcement there.
 */
class HazardAlerts {
    private var lastHazardId: String? = null
    private var sectionOver = false
    private var lastSection: SectionCheck? = null

    /** The section just driven to its end, set for one moment only, with its final average: for the summary. */
    var finished: SectionCheck? = null
        private set

    /**
     * The alerts for this moment. [speakAll] is the driver's choice for spoken instructions: off, only cameras
     * and sections are spoken. [sectionTone] is the speed warning setting. [warnings] says per kind whether there is
     * a sound, and whether a spoken line may follow it.
     */
    fun next(
        hazardId: String?,
        hazard: Hazard?,
        section: SectionCheck?,
        speedKmh: Int,
        roadLimitKmh: Int?,
        marginKmh: Int,
        speakAll: Boolean,
        sectionTone: Boolean,
        warnings: WarningPrefs = WarningPrefs(),
    ): List<Alert> {
        val alerts = mutableListOf<Alert>()
        if (hazardId != null && hazardId != lastHazardId && hazard != null) {
            alert(
                hazard,
                speedKmh,
                roadLimitKmh,
                marginKmh,
                speakAll,
                warnings[hazard.type].sound,
            )?.let { alerts += it }
        }
        lastHazardId = hazardId

        val average = section?.averageKmh
        val limit = section?.limitKmh
        val over = average != null && limit != null && average > limit + marginKmh
        if (over && !sectionOver && sectionTone) alerts += Alert(AlertSound.SECTION_OVER)
        sectionOver = over
        // Left the section at its end (not by turning off halfway): a closing tone and, by choice, the average.
        val ended =
            lastSection?.takeIf {
                section == null && it.remainingMeters <= SECTION_END_REACH_M && it.averageKmh != null
            }
        val choice = warnings[ReportType.AVERAGE_SPEED_CHECK].sound
        finished = ended?.takeIf { choice != WarningSound.NONE }
        ended?.let { sectionEnd(it, choice) }?.let { alerts += it }
        lastSection = section
        return alerts
    }

    companion object {
        /** How close to its end the section must have been when it left the route ahead, to count as driven. */
        private const val SECTION_END_REACH_M = 300

        /**
         * The closing tone at the end of a section, with "Einde trajectcontrole. Je reed gemiddeld 97 kilometer per
         * uur." when the driver chose speech; null without sound.
         */
        fun sectionEnd(section: SectionCheck, choice: WarningSound): Alert? {
            if (choice == WarningSound.NONE) return null
            val speech =
                section.averageKmh
                    ?.takeIf { choice == WarningSound.SPOKEN }
                    ?.let { "Einde trajectcontrole. Je reed gemiddeld $it kilometer per uur." }
            return Alert(AlertSound.SECTION_END, speech)
        }

        /** "Einde trajectcontrole · gemiddeld 97 km/u (max 100)": the summary on screen. */
        fun sectionSummary(section: SectionCheck): String =
            buildString {
                append("Einde trajectcontrole")
                section.averageKmh?.let { append(" · gemiddeld $it km/u") }
                section.limitKmh?.let { append(" (max $it)") }
            }

        /**
         * The sound and spoken line for one hazard, or null when the driver chose no sound for its kind ([choice]).
         * Cameras and sections are spoken whenever the driver chose speech; other kinds only with spoken
         * instructions on.
         */
        fun alert(
            hazard: Hazard,
            speedKmh: Int,
            roadLimitKmh: Int?,
            marginKmh: Int,
            speakAll: Boolean,
            choice: WarningSound = hazard.type.let { WarningPrefs()[it].sound },
        ): Alert? {
            if (choice == WarningSound.NONE) return null
            val type = hazard.type
            val sound = sound(type)
            val speech =
                when {
                    choice != WarningSound.SPOKEN -> null
                    type == ReportType.SPEED_CAMERA || type == ReportType.AVERAGE_SPEED_CHECK ->
                        enforcement(hazard, speedKmh, hazard.limitKmh ?: roadLimitKmh, marginKmh)
                    speakAll -> "Let op: ${spokenName(type)} over ${Format.distance(hazard.distanceMeters)}"
                    else -> null
                }
            return Alert(sound, speech)
        }

        fun sound(type: ReportType): AlertSound =
            when (type) {
                ReportType.SPEED_CAMERA -> AlertSound.CAMERA
                ReportType.AVERAGE_SPEED_CHECK -> AlertSound.SECTION
                ReportType.POLICE -> AlertSound.POLICE
                ReportType.ACCIDENT -> AlertSound.ACCIDENT
                ReportType.HAZARD, ReportType.STOPPED_VEHICLE -> AlertSound.HAZARD
                ReportType.ROADWORK -> AlertSound.ROADWORK
                ReportType.TRAFFIC_JAM -> AlertSound.JAM
                ReportType.ROAD_CLOSED -> AlertSound.CLOSED
                else -> AlertSound.NOTICE
            }

        /** Serious enough for a spoken line next to the sound. */
        val SERIOUS =
            setOf(
                ReportType.ACCIDENT,
                ReportType.HAZARD,
                ReportType.STOPPED_VEHICLE,
                ReportType.TRAFFIC_JAM,
                ReportType.ROAD_CLOSED,
                ReportType.ROADWORK,
            )

        /**
         * "Flitser, maximum snelheid 80 kilometer per uur", "Flitser, rood licht en snelheid. Maximum snelheid
         * 80 kilometer per uur", "Trajectcontrole, maximum snelheid 100 kilometer per uur"; at a camera with "Je rijdt te hard." when
         * the driver is over the limit
         */
        fun enforcement(
            hazard: Hazard,
            speedKmh: Int,
            limitKmh: Int?,
            marginKmh: Int,
        ): String {
            val subtype = hazard.subtype?.lowercase()
            val redLight = subtype?.startsWith("rood licht") == true
            val speedChecked = !redLight || subtype == "rood licht en snelheid"
            val what =
                when {
                    hazard.type == ReportType.AVERAGE_SPEED_CHECK -> "Trajectcontrole"
                    redLight && speedChecked -> "Flitser, rood licht en snelheid."
                    redLight -> "Flitser, rood licht"
                    else -> "Flitser"
                }
            val limit = limitKmh?.takeIf { speedChecked }
            val line =
                when {
                    limit == null -> what
                    what.endsWith(".") -> "$what Maximum snelheid $limit kilometer per uur"
                    else -> "$what, maximum snelheid $limit kilometer per uur"
                }
            // Only at a speed camera; elsewhere speeding is the plain warning tone, without words.
            val tooFast = hazard.type == ReportType.SPEED_CAMERA && limit != null && speedKmh > limit + marginKmh
            return if (tooFast) "$line. Je rijdt te hard." else line
        }

        private fun spokenName(type: ReportType): String =
            when (type) {
                ReportType.STOPPED_VEHICLE -> "stilstaand voertuig"
                ReportType.TRAFFIC_JAM -> "file"
                ReportType.ROAD_CLOSED -> "weg afgesloten"
                ReportType.ROADWORK -> "werkzaamheden"
                ReportType.HAZARD -> "gevaar"
                ReportType.ACCIDENT -> "ongeluk"
                else -> type.fullName.lowercase()
            }
    }
}
