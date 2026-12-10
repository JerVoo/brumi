package app.brumi.core.navigation

import app.brumi.core.model.EnergyCandidate
import app.brumi.core.model.VehicleEnergy
import kotlin.math.min

/**
 * When and where a trip needs a charging or fuel stop. Rules from the client:
 * - a stop is needed when the distance is more than 80 % of the range the car gives;
 * - at the destination and at each stop the battery or tank is above 10 %;
 * - for charging: a plug the car takes, the higher the power and the lower the price the better.
 * The detour (at most 10 minutes) is checked with the router by the caller.
 */
object EnergyPlanner {
    /** Share of the range that may be planned. */
    const val RANGE_SHARE = 0.8

    /** Battery or tank level (%) that must be left at the destination and at each stop. */
    const val MIN_LEFT_PERCENT = 10.0

    /** Largest detour for a stop, in seconds. */
    const val MAX_DETOUR_S = 600.0

    /** Charging stops are planned to 80 % battery, fuel stops to a full tank. */
    private const val CHARGE_TO_PERCENT = 80.0

    /** How far (metres) the car can go from here while keeping to both rules; null when the range is unknown. */
    fun usable(e: VehicleEnergy): Double? {
        val range = e.rangeMeters ?: return null
        val share = range * RANGE_SHARE
        val p = e.percent ?: return share
        if (p <= MIN_LEFT_PERCENT) return 0.0
        return min(share, range * (p - MIN_LEFT_PERCENT) / p)
    }

    /** True when [remainingMeters] cannot be driven within the rules. */
    fun needsStop(e: VehicleEnergy, remainingMeters: Double): Boolean = usable(e)?.let { remainingMeters > it } ?: false

    /** Expected battery or tank level on arrival after [meters]; null when unknown. */
    fun leftPercent(e: VehicleEnergy, meters: Double): Double? {
        val p = e.percent ?: return null
        val range = e.rangeMeters?.takeIf { it > 0 } ?: return null
        return p - meters * p / range
    }

    /** Expected range left after [meters]. */
    fun rangeLeft(e: VehicleEnergy, meters: Double): Double? = e.rangeMeters?.let { (it - meters).coerceAtLeast(0.0) }

    /** The energy after a stop: charged to 80 % or a full tank, the range scaled to that. */
    fun afterStop(e: VehicleEnergy): VehicleEnergy {
        val to = if (e.electric) CHARGE_TO_PERCENT else 100.0
        val range = e.rangeMeters ?: return e
        val p = e.percent?.takeIf { it > 1.0 }
        // Without a level the full range is unknown; assume the stop at least doubles what is left.
        val after = if (p != null) range / p * to else range * 2
        return e.copy(percent = if (p != null) to else null, rangeMeters = after)
    }

    /**
     * Where along the route (metres from here) the next stop should be: not before half of the usable distance,
     * so the stop is worth it, and not after the usable distance itself.
     */
    fun window(e: VehicleEnergy): ClosedFloatingPointRange<Double>? {
        val u = usable(e) ?: return null
        return (u * 0.5)..u
    }

    /**
     * How good a candidate is (higher is better), or null when it does not fit: outside [window], or a charger
     * without a plug the car takes. Charging: power counts most, then price, then whether a point is free.
     * Fuel: close to the road. Both: a little later on the route is better (fewer stops).
     */
    fun score(
        c: EnergyCandidate,
        e: VehicleEnergy,
        window: ClosedFloatingPointRange<Double>,
    ): Double? {
        if (c.alongMeters !in window) return null
        val span = (window.endInclusive - window.start).coerceAtLeast(1.0)
        val later = (c.alongMeters - window.start) / span
        val near = 1 - (c.offsetMeters / NEAR_M).coerceIn(0.0, 1.0)
        if (!e.electric) return 0.7 * near + 0.3 * later
        val p = c.place
        val kw =
            if (e.connectors.isEmpty()) {
                p.maxKw
            } else {
                val fits = p.connectors.filterKeys { it in e.connectors }
                if (fits.isEmpty()) return null
                fits.values.filterNotNull().maxOrNull()
            } ?: 0
        val power = min(kw, MAX_KW).toDouble() / MAX_KW
        val price = p.pricePerKwh?.let { 1 - ((it - CHEAP) / (DEAR - CHEAP)).coerceIn(0.0, 1.0) } ?: UNKNOWN_PRICE
        val free =
            when (val n = p.available) {
                null -> 0.5
                0 -> 0.0
                else -> if (n > 0) 1.0 else 0.0
            }
        return 0.5 * power + 0.3 * price + 0.1 * free + 0.05 * near + 0.05 * later
    }

    /** The candidates that fit, best first. */
    fun rank(
        candidates: List<EnergyCandidate>,
        e: VehicleEnergy,
        window: ClosedFloatingPointRange<Double>,
    ): List<EnergyCandidate> =
        candidates
            .mapNotNull { c ->
                score(c, e, window)?.let { c to it }
            }.sortedByDescending { it.second }
            .map { it.first }

    private const val MAX_KW = 300
    private const val CHEAP = 0.30
    private const val DEAR = 0.90
    private const val UNKNOWN_PRICE = 0.4
    private const val NEAR_M = 4_000.0
}
