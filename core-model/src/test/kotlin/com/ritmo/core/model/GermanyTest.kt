package com.ritmo.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GermanyTest {
    private fun at(
        lat: Double,
        lon: Double,
    ) = GeoPoint(lat, lon)

    @Test
    fun `German cities are restricted`() {
        listOf(
            at(50.94, 6.96), // Keulen
            at(52.52, 13.40), // Berlijn
            at(48.14, 11.58), // München
            at(53.55, 9.99), // Hamburg
            at(51.43, 6.76), // Duisburg
            at(52.21, 7.04), // Gronau, vlak over de grens
            at(50.78, 6.08), // Aken
        ).forEach { assertTrue("$it", Germany.enforcementRestricted(it)) }
    }

    @Test
    fun `cities in the Netherlands, Belgium and Luxembourg are not`() {
        listOf(
            at(52.09, 5.11), // Utrecht
            at(52.37, 4.90), // Amsterdam
            at(51.44, 5.48), // Eindhoven
            at(51.98, 5.90), // Arnhem
            at(53.22, 6.57), // Groningen
            at(52.22, 6.89), // Enschede
            at(50.85, 5.69), // Maastricht
            at(50.85, 4.35), // Brussel
            at(49.61, 6.13), // Luxemburg
        ).forEach { assertFalse("$it", Germany.enforcementRestricted(it)) }
    }

    @Test
    fun `the margin covers the strip just outside the simplified border`() {
        assertTrue(Germany.enforcementRestricted(at(52.21, 6.99))) // Glanerbrug, aan de grens bij Gronau
        assertFalse(Germany.contains(at(52.09, 5.11)))
    }
}
