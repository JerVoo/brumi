package app.brumi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapPlaceTest {
    private val at = GeoPoint(52.0, 5.0)

    @Test
    fun `charging summary shows free points, power and price`() {
        val p = MapPlace("a", PlaceKind.CHARGING, at, "Fastned", 3, 8, 300, 0.59)
        assertEquals("3/8 vrij · 300 kW · € 0,59/kWh", p.summary)
    }

    @Test
    fun `without status only the number of points`() {
        assertEquals("1 punt", MapPlace("a", PlaceKind.CHARGING, at, null, null, 1).summary)
        assertEquals("4 punten · 22 kW", MapPlace("a", PlaceKind.CHARGING, at, null, null, 4, 22).summary)
    }

    @Test
    fun `fuel stations have no summary`() {
        assertNull(MapPlace("c", PlaceKind.FUEL, at, "Shell").summary)
    }
}
