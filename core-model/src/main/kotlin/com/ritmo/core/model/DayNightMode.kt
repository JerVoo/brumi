package com.ritmo.core.model

/** How the app chooses between the day and the night variant of a theme. */
enum class DayNightMode(val label: String) {
    /** Night between sunset and sunrise at the current location. */
    SUN("Automatisch (zon)"),

    /** Follow the system's dark mode setting. */
    SYSTEM("Systeeminstelling"),
    DAY("Altijd dag"),
    NIGHT("Altijd nacht"),
    ;

    fun isNight(sunIsDown: Boolean, systemDark: Boolean): Boolean =
        when (this) {
            SUN -> sunIsDown
            SYSTEM -> systemDark
            DAY -> false
            NIGHT -> true
        }
}
