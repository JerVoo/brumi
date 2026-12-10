package app.brumi.server

import app.brumi.server.reports.OsmCameras
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OsmCamerasTest {
    @Test
    fun `reads cameras with direction and limit`() {
        val json =
            """
            {"elements":[
              {"type":"node","id":1,"lat":52.1,"lon":5.1,"tags":{"highway":"speed_camera","maxspeed":"80","direction":"SE"}},
              {"type":"node","id":2,"lat":52.2,"lon":5.2,"tags":{"highway":"speed_camera","maxspeed":"NL:urban","direction":"forward"}},
              {"type":"node","id":3,"lat":52.3,"lon":5.3,"tags":{"highway":"speed_camera","camera:direction":"270"}}
            ]}
            """.trimIndent()
        val cams = OsmCameras.parseCameras(json)
        assertEquals(3, cams.size)
        assertEquals(135.0, cams[0].heading)
        assertEquals(80, cams[0].limitKmh)
        assertNull(cams[1].heading)
        assertNull(cams[1].limitKmh)
        assertEquals(270.0, cams[2].heading)
    }

    @Test
    fun `one camera per gantry and none at section ends`() {
        fun cam(lat: Double, lon: Double, limit: Int? = null) =
            app.brumi.server.reports.SpeedCamera("$lat$lon", LatLon(lat, lon), null, limit, "vast", "osm")
        val section =
            app.brumi.server.reports.SpeedCamera("s", LatLon(52.0, 5.0), 90.0, 100, "traject", "osm", end = LatLon(52.0, 5.05))
        val tidy =
            OsmCameras.tidy(
                listOf(cam(52.1, 5.1), cam(52.1001, 5.1001, 80), cam(52.2, 5.2), cam(52.0002, 5.0), cam(52.0, 5.0502)),
                listOf(section),
            )
        assertEquals(2, tidy.size)
        assertEquals(80, tidy[0].limitKmh)
    }

    @Test
    fun `reads average speed sections from from and to nodes`() {
        val json =
            """
            {"elements":[
              {"type":"relation","id":9,"members":[{"type":"node","ref":10,"role":"from"},{"type":"way","ref":5,"role":"section"},
                {"type":"node","ref":11,"role":"to"}],"tags":{"enforcement":"average_speed","maxspeed":"100"}},
              {"type":"relation","id":8,"members":[{"type":"node","ref":10,"role":"from"}],"tags":{"enforcement":"average_speed"}},
              {"type":"node","id":10,"lat":52.09,"lon":5.12},
              {"type":"node","id":11,"lat":52.09,"lon":5.16}
            ]}
            """.trimIndent()
        val sections = OsmCameras.parseSections(json)
        assertEquals(1, sections.size)
        assertEquals("traject", sections[0].kind)
        assertEquals(100, sections[0].limitKmh)
        assertEquals(LatLon(52.09, 5.16), sections[0].end)
        assertEquals(90.0, sections[0].heading!!, 1.0)
    }

    @Test
    fun `marks speed cameras that check the red light and adds red light cameras`() {
        val speed = app.brumi.server.reports.SpeedCamera("a", LatLon(52.0, 5.0), null, 50, "vast", "osm")
        val other = app.brumi.server.reports.SpeedCamera("b", LatLon(52.1, 5.1), null, 80, "vast", "osm")
        // One device in the speed camera's box, two devices on one other crossing (one camera), one far away.
        val devices = listOf(LatLon(52.0001, 5.0), LatLon(52.05, 5.05), LatLon(52.0501, 5.0501))
        val all = OsmCameras.withRedLight(listOf(speed, other), devices)
        assertEquals(3, all.size)
        assertEquals(OsmCameras.KIND_RED_LIGHT_AND_SPEED, all[0].kind)
        assertEquals("vast", all[1].kind)
        assertEquals(OsmCameras.KIND_RED_LIGHT, all[2].kind)
        assertNull(all[2].limitKmh)
    }
}
