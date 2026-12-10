package app.brumi.core.model

/** What kind of vehicle. */
enum class VehicleType(val label: String, val icon: String) {
    CAR("Auto", "car"),
    MOTORCYCLE("Motor", "motorcycle"),
    VAN("Bestelbus", "van"),
    CAMPER("Camper", "camper"),
    TRUCK("Vrachtwagen", "truck"),
    BUS("Bus", "bus"),
}

/** Fuels as the vehicle takes them and fuel stations sell them; [key] as the server names them. */
enum class FuelType(val key: String, val label: String) {
    PETROL("petrol", "Benzine"),
    DIESEL("diesel", "Diesel"),
    LPG("lpg", "LPG"),
    CNG("cng", "Aardgas (CNG)"),
    LNG("lng", "LNG"),
    HYDROGEN("hydrogen", "Waterstof"),
    ;

    companion object {
        fun fromKey(key: String): FuelType? = entries.firstOrNull { it.key == key }
    }
}

/** How a vehicle is powered: one fuel, fully electric, or a plug-in hybrid that does both. */
enum class Drive(val label: String) {
    PETROL("Benzine"),
    DIESEL("Diesel"),
    LPG("LPG"),
    CNG("Aardgas (CNG)"),
    LNG("LNG"),
    HYDROGEN("Waterstof"),
    ELECTRIC("Elektrisch"),
    PLUGIN_HYBRID("Plug-in hybride"),
    ;

    /** The fuel it tanks; null for a fully electric vehicle. A plug-in hybrid runs on petrol. */
    val fuel: FuelType?
        get() =
            when (this) {
                PETROL, PLUGIN_HYBRID -> FuelType.PETROL
                DIESEL -> FuelType.DIESEL
                LPG -> FuelType.LPG
                CNG -> FuelType.CNG
                LNG -> FuelType.LNG
                HYDROGEN -> FuelType.HYDROGEN
                ELECTRIC -> null
            }

    val charges: Boolean get() = this == ELECTRIC || this == PLUGIN_HYBRID
}

/**
 * A vehicle the driver entered. Stored on the phone only; the licence plate never leaves it. Unknown properties
 * are null or empty, and filter nothing.
 */
data class Vehicle(
    val id: String,
    val description: String,
    val plate: String = "",
    val type: VehicleType? = null,
    val drive: Drive? = null,
    /** Plugs the vehicle takes; only for electric and plug-in hybrid. */
    val plugs: Set<Connector> = emptySet(),
) {
    /** "Tesla Model 3 · AB-123-C" */
    val title: String get() = listOf(description, plate).filter { it.isNotBlank() }.joinToString(" · ")

    /** "Auto · Elektrisch · CCS, Type 2" */
    val summary: String
        get() =
            listOfNotNull(
                type?.label,
                drive?.label,
                plugs.takeIf { drive?.charges == true && it.isNotEmpty() }?.joinToString(", ") { it.label },
            ).joinToString(" · ")

    /**
     * Whether this vehicle can use [place]. A charger needs a plug that fits (any charger when the plugs are not
     * given); a fuel station needs the fuel. A station whose fuels are not known counts as selling petrol and
     * diesel, the fuels nearly all stations have.
     */
    fun canUse(place: MapPlace): Boolean {
        val drive = drive ?: return true
        return when (place.kind) {
            PlaceKind.CHARGING ->
                drive.charges &&
                    (plugs.isEmpty() || place.connectors.isEmpty() || place.connectors.keys.any { fits(it) })
            PlaceKind.FUEL -> {
                val fuel = drive.fuel ?: return false
                if (place.fuels.isEmpty()) fuel in COMMON_FUELS else fuel in place.fuels
            }
        }
    }

    /** A CCS inlet also takes the AC plug of its kind. */
    private fun fits(c: Connector): Boolean =
        c in plugs ||
            (c == Connector.TYPE2 && Connector.CCS2 in plugs) ||
            (c == Connector.TYPE1 && Connector.CCS1 in plugs)

    private companion object {
        val COMMON_FUELS = setOf(FuelType.PETROL, FuelType.DIESEL)
    }
}
