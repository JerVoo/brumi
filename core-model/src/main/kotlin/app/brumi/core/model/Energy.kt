package app.brumi.core.model

/** Plug types, as the charging data and the car name them. */
enum class Connector(val key: String, val label: String) {
    TYPE1("type1", "Type 1"),
    TYPE2("type2", "Type 2"),
    CCS1("ccs1", "CCS1"),
    CCS2("ccs2", "CCS"),
    CHADEMO("chademo", "CHAdeMO"),
    TESLA("tesla", "Tesla"),
    ;

    /** Theme icon of the plug. */
    val icon: String get() = if (this == CCS2) "plug_ccs" else "plug_$key"

    companion object {
        fun fromKey(key: String): Connector? = entries.firstOrNull { it.key == key }
    }
}

/**
 * What the car tells about its energy (Android Auto): battery or tank level, the range it expects and, for an
 * electric car, the plugs it takes. Unknown values are null.
 */
data class VehicleEnergy(
    /** True for a fully electric car: it stops to charge; otherwise to refuel. */
    val electric: Boolean,
    /** Battery or tank level, 0 to 100. */
    val percent: Double? = null,
    val rangeMeters: Double? = null,
    val connectors: Set<Connector> = emptySet(),
) {
    val stopWord: String get() = if (electric) "laadstop" else "tankstop"
}

/** A charging location or fuel station near the route: [alongMeters] from here, [offsetMeters] beside it. */
data class EnergyCandidate(val place: MapPlace, val alongMeters: Double, val offsetMeters: Double)
