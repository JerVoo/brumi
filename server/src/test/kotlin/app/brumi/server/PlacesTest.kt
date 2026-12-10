package app.brumi.server

import app.brumi.server.places.NdwCharging
import app.brumi.server.places.OsmFuel
import app.brumi.server.places.PlacesService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlacesTest {
    private val tariffs =
        """
        [{"id":"t1","elements":[{"price_components":[{"type":"FLAT","price":0.0},{"type":"ENERGY","price":0.5,"vat":21}]}]},
         {"id":"t2","elements":[{"price_components":[{"type":"ENERGY","price":0.39}]}]},
         {"id":"t3","elements":[{"price_components":[{"type":"TIME","price":2.0}]}]}]
        """.trimIndent()

    private val locations =
        """
        [{"id":"a","coordinates":{"latitude":"52.09","longitude":"5.12"},"operator":{"name":"Fastned B.V."},"publish":true,
          "evses":[
            {"status":"AVAILABLE","connectors":[{"max_electric_power":300000,"tariff_ids":["t1"]}]},
            {"status":"CHARGING","connectors":[{"max_electric_power":50000,"tariff_ids":["t2"]}]},
            {"status":"AVAILABLE","connectors":[{"max_voltage":230,"max_amperage":16,"power_type":"AC_3_PHASE"}]},
            {"status":"REMOVED","connectors":[{"max_electric_power":350000}]}]},
         {"id":"b","coordinates":{"latitude":"52.1","longitude":"5.1"},"owner":{"name":"Gemeente"},
          "evses":[{"status":"UNKNOWN","connectors":[{"tariff_ids":["t3"]}]}]},
         {"id":"c","coordinates":null,"evses":[{"status":"AVAILABLE"}]},
         {"id":"d","coordinates":{"latitude":"52.2","longitude":"5.2"},"publish":false,"evses":[{"status":"AVAILABLE"}]}]
        """.trimIndent()

    @Test
    fun `reads free points, fastest connector and the lowest price per kWh`() {
        val prices = NdwCharging.tariffs(tariffs.byteInputStream())
        assertEquals(0.605, prices.getValue("t1"), 0.0001)
        assertEquals(2, prices.size)
        val list = NdwCharging.locations(locations.byteInputStream(), prices)
        assertEquals(listOf("a", "b"), list.map { it.id })
        val a = list[0]
        assertEquals("Fastned", a.operator)
        assertEquals(2, a.available)
        assertEquals(3, a.total)
        assertEquals(300, a.maxKw)
        assertEquals(0.39, a.pricePerKwh)
        // No status known: free points unknown; no energy price.
        assertNull(list[1].available)
        assertNull(list[1].pricePerKwh)
        assertNull(list[1].maxKw)
    }

    @Test
    fun `reads fuel stations with their brand`() {
        val json =
            """
            {"elements":[
              {"type":"node","id":1,"lat":52.0,"lon":5.0,"tags":{"amenity":"fuel","brand":"Shell","name":"Shell Utrecht"}},
              {"type":"way","id":2,"center":{"lat":52.1,"lon":5.1},"tags":{"amenity":"fuel","operator":"Tango"}},
              {"type":"node","id":3,"lat":52.2,"lon":5.2,"tags":{"amenity":"fuel","access":"private"}}
            ]}
            """.trimIndent()
        val fuel = OsmFuel.parse(json)
        assertEquals(listOf("n1", "w2"), fuel.map { it.id })
        assertEquals("Shell", fuel[0].brand)
        assertEquals("Tango", fuel[1].brand)
    }

    @Test
    fun `area gives what is in the box, fastest chargers first`() {
        val service = PlacesService()
        service.charging =
            NdwCharging.locations(locations.byteInputStream(), NdwCharging.tariffs(tariffs.byteInputStream()))
        val inBox = service.area(BBox(5.11, 52.08, 5.13, 52.095))
        assertEquals(listOf("a"), inBox.charging.map { it.id })
    }
}
