package app.brumi.core.model

/**
 * How much the spoken instructions say. Only the words change; when a prompt comes stays the same. [ALERTS] says
 * no turns at all, only the warnings (roadworks, jams, cameras) and the arrival.
 */
enum class VoiceDetail(val label: String, val description: String) {
    ALERTS("Alleen meldingen", "Geen afslagen, wel werkzaamheden, files en flitsers"),
    SHORT("Kort", "Alleen de afslag"),
    NORMAL("Normaal", "Met wegnaam en richting"),
    FULL("Uitgebreid", "Ook rijstroken en wat er daarna komt"),
}
