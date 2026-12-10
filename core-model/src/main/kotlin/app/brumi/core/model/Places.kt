package app.brumi.core.model

import java.util.Locale

/** What kind of place, with the theme icon it is drawn with. */
enum class PlaceKind(val icon: String) {
    CHARGING("charge"),
    FUEL("fuel"),
}

/**
 * A charging location or fuel station on the map. For charging: free points ([available], null when the operator
 * gives no status) of [total], the fastest connector and the ad hoc price per kWh, as far as known.
 */
data class MapPlace(
    val id: String,
    val kind: PlaceKind,
    val point: GeoPoint,
    /** Operator (charging) or brand (fuel). */
    val name: String?,
    val available: Int? = null,
    val total: Int? = null,
    val maxKw: Int? = null,
    val pricePerKwh: Double? = null,
    /** Plug types with the fastest power (kW) of each; empty when unknown. */
    val connectors: Map<Connector, Int?> = emptyMap(),
    /** "Stationsweg 12, Utrecht", when known. */
    val address: String? = null,
    /** Station or location name ("Shell Waterlinieweg", "Fastned Velsen"). */
    val title: String? = null,
    /** Fuels a fuel station sells; empty when not known. */
    val fuels: Set<FuelType> = emptySet(),
    /** What charging costs here, as far as the operator publishes it. */
    val tariff: ChargingTariff? = null,
) {
    /** Short line on the map: "3/8 · 300 kW · € 0,59"; null for fuel stations. */
    val shortSummary: String?
        get() {
            if (kind != PlaceKind.CHARGING) return null
            val parts =
                listOfNotNull(
                    total?.let { t -> available?.let { "$it/$t" } ?: "$t×" },
                    maxKw?.let { "$it kW" },
                    pricePerKwh?.let { "€ " + String.format(Locale.forLanguageTag("nl-NL"), "%.2f", it) },
                )
            return parts.joinToString(" · ").ifEmpty { null }
        }

    /** "3/8 vrij · 150 kW · € 0,59/kWh"; for fuel stations nothing. */
    val summary: String?
        get() {
            if (kind != PlaceKind.CHARGING) return null
            val parts =
                listOfNotNull(
                    total?.let { t -> available?.let { "$it/$t vrij" } ?: "$t ${if (t == 1) "punt" else "punten"}" },
                    maxKw?.let { "$it kW" },
                    pricePerKwh?.let { "€ " + String.format(Locale.forLanguageTag("nl-NL"), "%.2f", it) + "/kWh" },
                )
            return parts.joinToString(" · ").ifEmpty { null }
        }

    /** Fast charging (50 kW or more): drawn with a bolt in the accent colour by the default theme. */
    val fast: Boolean get() = (maxKw ?: 0) >= FAST_KW

    /** All points taken (or out of order): drawn muted. */
    val full: Boolean get() = available == 0

    companion object {
        const val FAST_KW = 50
    }
}

/**
 * A charging tariff in euro, VAT included: per kWh, a start fee per session, per hour of charging, and an idle or
 * parking fee per hour, from [idleAfterMinutes] on ("congestion" or "blocking" fee). Null where not charged.
 */
data class ChargingTariff(
    val perKwh: Double? = null,
    val perSession: Double? = null,
    val perHour: Double? = null,
    val idlePerHour: Double? = null,
    val idleAfterMinutes: Int? = null,
)

/** The part of the map on screen, with its zoom level. */
data class MapArea(val west: Double, val south: Double, val east: Double, val north: Double, val zoom: Double)
