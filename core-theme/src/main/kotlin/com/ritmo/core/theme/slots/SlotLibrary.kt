package com.ritmo.core.theme.slots

/**
 * Slot implementations that theme packages can refer to by name. A theme package says
 * `"slots": { "vehicle": "pixel" }` and gets [PixelSlots.vehicle]. New code-based slot styles are
 * registered here; everything else about a theme stays data.
 */
object SlotLibrary {
    /** Per style: applies the style's implementation of one slot, or returns null if the style has none. */
    private val styles: Map<String, (ThemeSlots, String) -> ThemeSlots?> =
        mapOf(
            "default" to ::defaultStyle,
            "pixel" to ::pixelStyle,
        )

    /** Returns the default slots with the given overrides (slot name to style name) applied. */
    fun build(
        overrides: Map<String, String>,
    ): ThemeSlots =
        overrides.entries.fold(ThemeSlots()) { slots, (slot, style) ->
            require(slot in ThemeSlots.NAMES) { "Unknown slot '$slot'. Known: ${ThemeSlots.NAMES}" }
            val apply =
                styles[style] ?: throw IllegalArgumentException("Unknown slot style '$style'. Known: ${styles.keys}")
            apply(slots, slot)
                ?: throw IllegalArgumentException("Style '$style' has no implementation for slot '$slot'")
        }

    private fun defaultStyle(slots: ThemeSlots, slot: String): ThemeSlots? =
        if (slot in
            ThemeSlots.NAMES
        ) {
            slots
        } else {
            null
        }

    private fun pixelStyle(slots: ThemeSlots, slot: String): ThemeSlots? =
        when (slot) {
            "reportTooltip" -> slots.copy(reportTooltip = PixelSlots.reportTooltip)
            "instructionBanner" -> slots.copy(instructionBanner = PixelSlots.instructionBanner)
            "instructionCompact" -> slots.copy(instructionCompact = PixelSlots.instructionCompact)
            "actionButton" -> slots.copy(actionButton = PixelSlots.actionButton)
            "vehicle" -> slots.copy(vehicle = PixelSlots.vehicle)
            else -> null
        }
}
