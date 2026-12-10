package app.brumi.core.data.settings

import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MyPlacesTest {
    private val home = Place("Biltstraat 120", "Utrecht", GeoPoint(52.093, 5.135))
    private val gym = MyPlace("gym", "Sportschool", "sport", Place("Basic-Fit", "Utrecht", GeoPoint(52.08, 5.1)))

    @Test
    fun `Thuis and Werk always come with the own places, in the chosen order`() {
        val list = myPlaces(home, null, listOf(gym), listOf("gym", "home"), mapOf("gym" to 4))
        assertEquals(listOf("gym", "home", "work"), list.map { it.id })
        assertEquals(4, list.first().uses)
        assertEquals(listOf("Thuis", "Werk"), list.filter { it.fixed }.map { it.name })
    }

    @Test
    fun `a trip counts for the place it ends at, within a hundred metres`() {
        val list = myPlaces(home, null, listOf(gym), emptyList(), emptyMap())
        assertEquals("home", placeAt(list, GeoPoint(52.0935, 5.1352))?.id)
        assertNull(placeAt(list, GeoPoint(52.0, 5.0)))
    }

    @Test
    fun `own places, addresses and counts survive storing`() {
        assertEquals(listOf(gym), decodeMyPlaces(encodeMyPlaces(listOf(gym))))
        assertEquals(mapOf("home" to 2), decodeUses(encodeUses(mapOf("home" to 2))))
        assertEquals(emptyList<MyPlace>(), decodeMyPlaces("kapot"))
    }
}
