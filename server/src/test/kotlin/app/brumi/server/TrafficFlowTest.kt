package app.brumi.server

import app.brumi.server.traffic.FlowLinks
import app.brumi.server.traffic.MeasurementSite
import app.brumi.server.traffic.SegmentShapes
import app.brumi.server.traffic.TrafficService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrafficFlowTest {
    // A12 eastbound every ~680 m (0.01° lon), and one site on the other carriageway.
    private val east = (0..5).map { MeasurementSite("e$it", LatLon(52.0, 5.0 + it * 0.01), 90.0, "A12") }
    private val west = MeasurementSite("w0", LatLon(52.0003, 5.015), 270.0, "A12")
    private val sites = (east + west).associateBy { it.id }

    @Test
    fun `each site links to the next one downstream on its own carriageway`() {
        val links = FlowLinks.build(sites)
        assertEquals("e1", links["e0"])
        assertEquals("e5", links["e4"])
        assertNull(links["e5"])
        assertTrue(links.values.none { it == "w0" } && links["w0"] == null)
    }

    @Test
    fun `slow stretches become coloured road with their delay`() {
        val shapes = SegmentShapes(null)
        east.zipWithNext().forEach { (a, b) -> shapes.put(a, b, listOf(a.position, b.position)) }
        val traffic = TrafficService(shapes)
        traffic.update {
            it.copy(
                sites = sites,
                links = FlowLinks.build(sites),
                speeds = mapOf("e0" to 110.0, "e1" to 20.0, "e2" to 20.0, "e3" to 50.0, "e4" to 110.0, "e5" to 110.0),
            )
        }
        val features = Json.parseToJsonElement(traffic.area(BBox(4.9, 51.9, 5.2, 52.1), withFlow = true)).jsonObject["features"]!!.jsonArray
        val props = features.map { it.jsonObject["properties"]!!.jsonObject.mapValues { v -> v.value.jsonPrimitive.content } }
        val flow = props.filter { it["flow"] == "1" }
        assertEquals(listOf("file", "druk", "druk"), flow.map { it["level"] })
        val delay = props.single { it.containsKey("delay") }
        assertEquals("file", delay["level"])
        assertTrue(delay["delay"]!!.matches(Regex("""\+\d+ min""")))
    }

    @Test
    fun `no straight lines while the road shape is unknown, and old apps get dots`() {
        val traffic = TrafficService()
        traffic.update {
            it.copy(sites = sites, links = FlowLinks.build(sites), speeds = mapOf("e1" to 20.0, "e2" to 20.0))
        }
        val box = BBox(4.9, 51.9, 5.2, 52.1)
        listOf(true, false).forEach { withFlow ->
            val types =
                Json.parseToJsonElement(traffic.area(box, withFlow)).jsonObject["features"]!!.jsonArray.map {
                    it.jsonObject["geometry"]!!.jsonObject["type"]!!.jsonPrimitive.content
                }
            assertTrue(types.isNotEmpty() && types.all { it == "Point" })
        }
    }
}
