package app.brumi.core.model

/** What the driver hears for one kind of warning on the way. */
enum class WarningSound(val label: String, val description: String) {
    NONE("Geen geluid", "Geen geluid en geen waarschuwing in beeld"),
    TONE("Alleen geluid", "Een korte toon en de waarschuwing in beeld"),
    SPOKEN("Geluid en gesproken tekst", "Een toon, de waarschuwing in beeld en een gesproken zin"),
}

/** The driver's choice for one kind of warning: on the map or not, and what they hear. */
data class WarningPref(val onMap: Boolean, val sound: WarningSound)

/** As Brumi works out of the box: everything on the map, serious warnings and enforcement spoken. */
val ReportType.defaultWarning: WarningPref
    get() =
        WarningPref(
            onMap = true,
            sound =
                when (this) {
                    ReportType.SPEED_CAMERA,
                    ReportType.AVERAGE_SPEED_CHECK,
                    ReportType.ACCIDENT,
                    ReportType.HAZARD,
                    ReportType.STOPPED_VEHICLE,
                    ReportType.TRAFFIC_JAM,
                    ReportType.ROAD_CLOSED,
                    ReportType.ROADWORK,
                    -> WarningSound.SPOKEN
                    else -> WarningSound.TONE
                },
        )

/** The driver's choices per kind; a kind not in [chosen] keeps its [defaultWarning]. */
data class WarningPrefs(val chosen: Map<ReportType, WarningPref> = emptyMap()) {
    operator fun get(type: ReportType): WarningPref = chosen[type] ?: type.defaultWarning

    fun with(type: ReportType, pref: WarningPref): WarningPrefs = WarningPrefs(chosen + (type to pref))

    /** "flitser=1:SPOKEN,file=0:TONE" */
    fun encode(): String =
        chosen.entries.joinToString(
            ",",
        ) { (t, p) -> "${t.key}=${if (p.onMap) 1 else 0}:${p.sound.name}" }

    companion object {
        fun decode(text: String): WarningPrefs =
            WarningPrefs(
                text
                    .split(',')
                    .mapNotNull { item ->
                        val (key, value) = item.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                        val type = ReportType.entries.firstOrNull { it.key == key } ?: return@mapNotNull null
                        val (map, sound) = value.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                        val s = WarningSound.entries.firstOrNull { it.name == sound } ?: return@mapNotNull null
                        type to WarningPref(map == "1", s)
                    }.toMap(),
            )
    }
}
