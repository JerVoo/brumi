package app.brumi.core.navigation

import kotlin.math.max

/**
 * Cleans up a stream of position fixes from several providers (GPS, fused, network) so the vehicle does not jump:
 * - fixes older than the last accepted one are dropped (providers deliver out of order);
 * - while a precise fix is recent, much less precise ones (a network position after a GPS one) are dropped;
 * - a fix that would mean an impossible speed is dropped, unless several in a row agree (a real jump, for
 *   example after a tunnel), so the filter can never lock on a wrong position.
 */
class FixFilter(
    private val preciseMeters: Double = PRECISE_METERS,
) {
    private var last: LocationFix? = null
    private var lastPreciseMillis: Long? = null

    /** Implausible jumps rejected in a row; imprecise fixes do not count. */
    private var rejectedInARow = 0

    fun accept(fix: LocationFix): Boolean {
        val previous = last
        val time = fix.timeMillis
        if (previous == null || time == null || previous.timeMillis == null) return take(fix)
        val previousTime = previous.timeMillis
        if (time <= previousTime) return false

        val accuracy = fix.accuracyMeters
        val recentPrecise = lastPreciseMillis?.let { time - it <= PRECISE_VALID_MILLIS } == true
        if (recentPrecise &&
            accuracy != null &&
            accuracy > max(preciseMeters * 2, (previous.accuracyMeters ?: 0.0) * 3)
        ) {
            return false
        }

        val seconds = (time - previousTime) / 1000.0
        val margin = (accuracy ?: preciseMeters) + (previous.accuracyMeters ?: preciseMeters) + JUMP_SLACK_METERS
        val moved = fix.point.distanceTo(previous.point)
        val possible = max(MAX_SPEED_MPS, max(fix.speedMps, previous.speedMps) * 1.5) * seconds + margin
        if (moved > possible && rejectedInARow < JUMP_CONFIRMATIONS) return reject()

        return take(fix)
    }

    /** Forgets everything: the next fix is taken as it is (after the app was in the background for a while). */
    fun reset() {
        last = null
        lastPreciseMillis = null
        rejectedInARow = 0
    }

    private fun take(fix: LocationFix): Boolean {
        last = fix
        rejectedInARow = 0
        val accuracy = fix.accuracyMeters
        if (accuracy != null && accuracy <= preciseMeters && fix.timeMillis != null) lastPreciseMillis = fix.timeMillis
        return true
    }

    private fun reject(): Boolean {
        rejectedInARow++
        return false
    }

    companion object {
        /** A fix at least this accurate counts as precise (GPS in the open is usually 3–15 m). */
        const val PRECISE_METERS = 25.0

        /** How long a precise fix keeps less precise ones out. */
        const val PRECISE_VALID_MILLIS = 10_000L

        /** Faster than any car: 250 km/h. */
        const val MAX_SPEED_MPS = 70.0

        const val JUMP_SLACK_METERS = 30.0

        /** After this many rejected fixes in a row the next one is taken anyway. */
        const val JUMP_CONFIRMATIONS = 3
    }
}
