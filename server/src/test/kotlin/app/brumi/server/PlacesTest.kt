package app.brumi.server

import app.brumi.server.places.ChargingDto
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
        assertEquals(0.61, prices.getValue("t1").perKwh)
        assertEquals(2.0, prices.getValue("t3").perHour)
        assertEquals(3, prices.size)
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
        assertEquals(2.0, list[1].tariff?.perHour)
    }

    @Test
    fun `session, charging time and idle fees`() {
        val json =
            """
            [{"id":"t","elements":[
               {"price_components":[{"type":"ENERGY","price":0.5,"vat":21},{"type":"FLAT","price":0.35}]},
               {"price_components":[{"type":"TIME","price":1.0}]},
               {"price_components":[{"type":"TIME","price":6.0}],"restrictions":{"min_duration":3600}}]},
             {"id":"p","elements":[{"price_components":[{"type":"PARKING_TIME","price":3.0}]}]},
             {"id":"free","elements":[{"price_components":[{"type":"ENERGY","price":0.0}]}]}]
            """.trimIndent()
        val t = NdwCharging.tariffs(json.byteInputStream())
        assertEquals(setOf("t", "p"), t.keys)
        val a = t.getValue("t")
        assertEquals(0.61, a.perKwh)
        assertEquals(0.35, a.perSession)
        assertEquals(1.0, a.perHour)
        assertEquals(6.0, a.idlePerHour)
        assertEquals(60, a.idleAfterMinutes)
        assertEquals(3.0, t.getValue("p").idlePerHour)
        assertNull(t.getValue("p").idleAfterMinutes)
    }

    @Test
    fun `fuels from the station tags`() {
        val tags =
            mapOf(
                "fuel:octane_95" to "yes",
                "fuel:e10" to "yes",
                "fuel:diesel" to "yes",
                "fuel:lpg" to "no",
                "fuel:h70" to "yes",
            )
        assertEquals(listOf("diesel", "hydrogen", "petrol"), OsmFuel.fuels(tags))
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

    @Test
    fun `connectors per plug type with their fastest power`() {
        val json =
            """
            [{"id":"x","coordinates":{"latitude":"52.0","longitude":"5.0"},
              "evses":[{"status":"AVAILABLE","connectors":[{"standard":"IEC_62196_T2_COMBO","max_electric_power":150000}]},
                       {"status":"AVAILABLE","connectors":[{"standard":"IEC_62196_T2_COMBO","max_electric_power":300000},
                                                           {"standard":"CHADEMO","max_electric_power":50000}]},
                       {"status":"AVAILABLE","connectors":[{"standard":"IEC_62196_T2","max_electric_power":22000}]}]}]
            """.trimIndent()
        val c = NdwCharging.locations(json.byteInputStream(), emptyMap()).single().connectors
        assertEquals(listOf("ccs2" to 300, "chademo" to 50, "type2" to 22), c.map { it.type to it.kw })
    }

    @Test
    fun `along gives places near the route in the window, in driving order`() {
        val service = PlacesService()
        fun charger(id: String, lat: Double, lon: Double) = ChargingDto(id, lat, lon, null, 1, 1, 50, null)
        service.charging =
            listOf(
                charger("near-start", 52.0, 5.005),
                charger("near-middle", 52.0, 5.3),
                charger("far-off", 52.2, 5.3),
                charger("near-end", 52.0, 5.6),
            )
        // About 41 km straight east.
        val line = RouteLine((0..60).map { LatLon(52.0, 5.0 + it * 0.01) })
        val found = service.along(line, "charging", 10_000.0, 45_000.0, 3_000.0)
        assertEquals(listOf("near-middle", "near-end"), found.map { it.charging!!.id })
        assertEquals(20_500.0, found[0].along.toDouble(), 600.0)
    }
}

