package app.brumi.core.navigation

/**
 * A tone for matrix signs: when the next sign shows something else than the sign before it (or, with no recent
 * sign before it, than the road's limit), and again when what that sign shows changes while the driver
 * approaches it. A row of gantries all showing the same 90 beeps once.
 */
class MatrixAlerts(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val heard = HashMap<String, Int?>()

    /** The sign before the next one, and when it was last seen. */
    private var lastKey: String? = null
    private var lastAt = 0L

    /** [currentLimitKmh]: the limit that holds now. Returns the tone to play, or null. */
    fun next(
        sign: NextSign?,
        currentLimitKmh: Int?,
    ): Alert? {
        if (sign == null) return null
        val now = clock()
        val prior = lastKey?.takeIf { it != sign.key && now - lastAt <= RECENT_MS }
        // What holds when reaching a new sign: what the sign before it showed (blank: the road's limit).
        val holding = if (prior != null) heard[prior] ?: currentLimitKmh else currentLimitKmh
        lastKey = sign.key
        lastAt = now
        val known = heard.containsKey(sign.key)
        val before = heard[sign.key]
        heard[sign.key] = sign.limitKmh
        if (heard.size > MAX_REMEMBERED) heard.keys.firstOrNull()?.let(heard::remove)
        val shown = sign.limitKmh
        return when {
            // A sign that changes while we approach it.
            known && shown != before && shown != null -> Alert(AlertSound.MATRIX, null)
            // A new sign: only when it differs from the limit that holds.
            !known && shown != null && shown != holding -> Alert(AlertSound.MATRIX, null)
            else -> null
        }
    }

    private companion object {
        const val MAX_REMEMBERED = 64

        /** A sign seen longer ago than this no longer sets the expected speed. */
        const val RECENT_MS = 3 * 60_000L
    }
}
