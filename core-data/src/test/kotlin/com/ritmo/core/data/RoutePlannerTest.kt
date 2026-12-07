package com.ritmo.core.data

import com.ritmo.core.data.routing.RoutePlanner
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Place
import com.ritmo.core.model.Route
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutePlannerTest {
    private val place = Place("Werk", "", GeoPoint(52.0, 5.0))

    private fun route(
        km: Double,
        min: Double,
    ) = Route(emptyList(), emptyList(), km * 1_000, min * 60, place)

    @Test
    fun `fastest first, then the motorway-free route and one alternative, without duplicates`() {
        val choices =
            RoutePlanner.combine(
                routes = listOf(route(21.0, 18.0), route(21.1, 18.5), route(24.0, 22.0), route(26.0, 25.0)),
                noMotorway = route(17.0, 27.0),
            )
        assertEquals(listOf("Snelste", "Alternatief", "Zonder snelweg"), choices.map { it.label })
        assertEquals(listOf(21.0, 24.0, 17.0), choices.map { it.route.lengthMeters / 1_000 })
    }

    @Test
    fun `a motorway-free route equal to the fastest is not offered twice`() {
        val choices = RoutePlanner.combine(listOf(route(5.0, 12.0)), noMotorway = route(5.05, 12.0))
        assertEquals(listOf("Snelste"), choices.map { it.label })
    }
}
