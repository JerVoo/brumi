package app.brumi.core.navigation

/**
 * A tone for matrix signs: when the next sign shows another speed than the limit that holds now (the road's,
 * or the last sign's), and again when what that sign shows changes while the driver approaches it. Signs that
 * repeat the limit that already holds stay silent.
 */
class MatrixAlerts {
    private val heard = HashMap<String, Int?>()

    /** [currentLimitKmh]: the limit that holds now. Returns the tone to play, or null. */
    fun next(
        sign: NextSign?,
        currentLimitKmh: Int?,
    ): Alert? {
        if (sign == null) return null
        val known = heard.containsKey(sign.key)
        val before = heard[sign.key]
        heard[sign.key] = sign.limitKmh
        if (heard.size > MAX_REMEMBERED) heard.keys.firstOrNull()?.let(heard::remove)
        val shown = sign.limitKmh
        return when {
            // A sign that changes while we approach it.
            known && shown != before && shown != null -> Alert(AlertSound.MATRIX, null)
            // A new sign: only when it differs from the limit that holds.
            !known && shown != null && shown != currentLimitKmh -> Alert(AlertSound.MATRIX, null)
            else -> null
        }
    }

    private companion object {
        const val MAX_REMEMBERED = 64
    }
}
