package app.brumi.core.navigation

import app.brumi.core.model.Connector
import app.brumi.core.model.EnergyCandidate
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.MapPlace
import app.brumi.core.model.PlaceKind
import app.brumi.core.model.VehicleEnergy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergyPlannerTest {
    private val ev =
        VehicleEnergy(
            true,
            percent = 60.0,
            rangeMeters = 300_000.0,
            connectors = setOf(Connector.TYPE2, Connector.CCS2),
        )

    @Test
    fun `a stop is needed beyond 80 percent of the range`() {
        assertFalse(EnergyPlanner.needsStop(ev, 230_000.0))
        assertTrue(EnergyPlanner.needsStop(ev, 245_000.0))
    }

    @Test
    fun `at least 10 percent is left at the destination`() {
        // 20 % for 100 km: 80 % of the range would leave only 4 %.
        val low = VehicleEnergy(false, percent = 20.0, rangeMeters = 100_000.0)
        assertEquals(50_000.0, EnergyPlanner.usable(low)!!, 1.0)
        assertTrue(EnergyPlanner.needsStop(low, 60_000.0))
        assertEquals(14.0, EnergyPlanner.leftPercent(low, 30_000.0)!!, 0.01)
    }

    @Test
    fun `unknown range never asks for a stop`() {
        assertFalse(EnergyPlanner.needsStop(VehicleEnergy(true), 900_000.0))
    }

    @Test
    fun `after a charge to 80 percent the range grows accordingly`() {
        val after = EnergyPlanner.afterStop(ev)
        assertEquals(80.0, after.percent!!, 0.01)
        assertEquals(400_000.0, after.rangeMeters!!, 1.0)
    }

    private fun charger(id: String, kw: Map<Connector, Int>, price: Double?, along: Double, available: Int? = 2) =
        EnergyCandidate(
            MapPlace(id, PlaceKind.CHARGING, GeoPoint(52.0, 5.0), id, available, 4, kw.values.maxOrNull(), price, kw),
            along,
            500.0,
        )

    @Test
    fun `fast, cheap chargers with the right plug come first`() {
        val window = EnergyPlanner.window(ev)!!
        val ranked =
            EnergyPlanner.rank(
                listOf(
                    charger("slow", mapOf(Connector.TYPE2 to 22), 0.35, 150_000.0),
                    charger("fast-dear", mapOf(Connector.CCS2 to 300), 0.89, 150_000.0),
                    charger("fast-cheap", mapOf(Connector.CCS2 to 300), 0.49, 150_000.0),
                    charger("chademo", mapOf(Connector.CHADEMO to 100), 0.30, 150_000.0),
                    charger("too-early", mapOf(Connector.CCS2 to 300), 0.30, 20_000.0),
                ),
                ev,
                window,
            )
        assertEquals(listOf("fast-cheap", "fast-dear", "slow"), ranked.map { it.place.id })
    }

    @Test
    fun `a charger without a fitting plug is skipped`() {
        val c = charger("chademo", mapOf(Connector.CHADEMO to 100), 0.30, 150_000.0)
        assertNull(EnergyPlanner.score(c, ev, EnergyPlanner.window(ev)!!))
    }
}
