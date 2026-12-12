package app.brumi.core.model

/**
 * Every kind of situation a driver can report or be warned about.
 * [key] is the stable identifier used in theme packages (icon sets, colours) and the backend.
 */
enum class ReportType(val key: String, val label: String, val subtypes: List<String>) {
    SPEED_CAMERA("flitser", "Flitser", listOf("Mobiel", "Vast", "Traject")),
    TRAFFIC_JAM("file", "File", listOf("Langzaam", "Stilstand")),
    POLICE("politie", "Politie", listOf("Controle", "Zichtbaar")),
    ACCIDENT("ongeluk", "Ongeluk", listOf("Mijn kant", "Andere kant")),
    HAZARD("gevaar", "Gevaar", listOf("Object", "Dier", "Glad")),
    ROADWORK("werk", "Werk", listOf("Strook dicht", "Versmald")),
    AVERAGE_SPEED_CHECK("traject", "Trajectcontrole", emptyList()),
    STOPPED_VEHICLE("stil", "Stilstaand voertuig", listOf("Vluchtstrook", "Rijstrook")),
    BAD_ROAD("wegdek", "Slecht wegdek", listOf("Gaten", "Hobbels")),
    ROAD_CLOSED("dicht", "Weg dicht", listOf("Weg", "Afrit")),
    BREAKDOWN("pech", "Pech", listOf("Vluchtstrook", "Rijstrook")),
    ;

    /**
     * The whole name, where there is room for it (settings, the map): "Werkzaamheden" instead of the tile's "Werk",
     * "Voertuig met pech" instead of "Pech".
     */
    val fullName: String
        get() =
            when (this) {
                ROADWORK -> "Werkzaamheden"
                BREAKDOWN -> "Voertuig met pech"
                else -> label
            }

    /** Enforcement reports are hidden and cannot be placed in Germany (StVO § 23 lid 1c). */
    val isEnforcement: Boolean get() = this == SPEED_CAMERA || this == POLICE || this == AVERAGE_SPEED_CHECK

    companion object {
        /** The ten tiles on the report screen, in prototype order. */
        val reportable: List<ReportType> =
            listOf(
                SPEED_CAMERA,
                TRAFFIC_JAM,
                POLICE,
                ACCIDENT,
                HAZARD,
                ROADWORK,
                STOPPED_VEHICLE,
                BAD_ROAD,
                ROAD_CLOSED,
                BREAKDOWN,
            )

        fun fromKey(key: String): ReportType? = entries.firstOrNull { it.key == key }
    }
}
