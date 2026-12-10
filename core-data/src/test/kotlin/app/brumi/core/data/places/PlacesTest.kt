package app.brumi.core.data.places

import app.brumi.core.model.GeoPoint
import app.brumi.core.model.MapArea
import app.brumi.core.model.MapPlace
import app.brumi.core.model.Place
import app.brumi.core.model.PlaceKind
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlacesTest {
    @Test
    fun `parses charging locations and fuel stations`() {
        val json =
            Json.parseToJsonElement(
                """
                {"charging":[{"id":"a","lat":52.1,"lon":5.1,"operator":"Fastned","available":2,"total":4,"maxKw":300,"pricePerKwh":0.59},
                             {"id":"b","lat":52.2,"lon":5.2,"total":1}],
                 "fuel":[{"id":"n1","lat":52.0,"lon":5.0,"brand":"Shell","name":"Shell A12"},{"id":"n2","lat":52.0,"lon":5.0,"name":"Pomp"}]}
                """.trimIndent(),
            )
        val places = BrumiPlaces.parse(json)
        assertEquals(listOf("a", "b", "n1", "n2"), places.map { it.id })
        assertEquals(PlaceKind.CHARGING, places[0].kind)
        assertEquals("Fastned", places[0].name)
        assertEquals(300, places[0].maxKw)
        assertNull(places[1].available)
        assertEquals("Shell", places[2].name)
        assertEquals("Pomp", places[3].name)
    }

    @Test
    fun `small pans ask the same block, zoomed out nothing`() {
        val a = MapPlacesLoader.block(MapArea(5.101, 52.071, 5.142, 52.118, 14.0))
        val b = MapPlacesLoader.block(MapArea(5.104, 52.074, 5.145, 52.121, 14.2))
        assertEquals(a, b)
        assertEquals(5.10, a!!.west, 1e-9)
        assertEquals(52.15, a.north, 1e-9)
        assertNull(MapPlacesLoader.block(MapArea(4.0, 51.0, 6.0, 53.0, 14.0)))
        assertNull(MapPlacesLoader.block(MapArea(5.1, 52.0, 5.2, 52.1, 10.0)))
    }

    @Test
    fun `search results get the nearest charging location within 80 m`() {
        val station = Place("Laadstation", "Utrecht", GeoPoint(52.0900, 5.1200))
        val far = Place("Ander", "Utrecht", GeoPoint(52.1000, 5.1200))
        val known =
            listOf(
                MapPlace("a", PlaceKind.CHARGING, GeoPoint(52.0904, 5.1201), "Fastned", 2, 4, 300, 0.59),
                MapPlace("b", PlaceKind.CHARGING, GeoPoint(52.0920, 5.1200), "Allego", 1, 2, 22, 0.45),
                MapPlace("c", PlaceKind.FUEL, GeoPoint(52.1000, 5.1200), "Shell"),
            )
        val matched = matchCharging(listOf(station, far), known)
        assertEquals("a", matched[station]?.id)
        assertNull(matched[far])
    }
}
