package app.brumi.ui.route

import app.brumi.core.model.GeoPoint
import app.brumi.core.model.JamStretch
import app.brumi.core.model.MapMark
import app.brumi.core.model.Place
import app.brumi.core.model.ReportType
import app.brumi.core.model.RoadReport
import app.brumi.core.model.Route
import app.brumi.core.model.RouteReport
import app.brumi.core.model.TrafficAlong
import app.brumi.core.model.TrafficEvent
import app.brumi.core.model.WarningPrefs
import org.junit.Assert.assertEquals
import org.junit.Test

class DelayMarksTest {
    private val points = listOf(GeoPoint(52.0, 5.0), GeoPoint(52.0, 5.2))
    private val route = Route(points, emptyList(), 13_700.0, 600.0, Place("B", "", points.last()))

    @Test
    fun `jams with their delay and roadworks on the chosen route, not a slow patch that costs nothing`() {
        val along =
            TrafficAlong(
                events =
                    listOf(
                        TrafficEvent("w", ReportType.ROADWORK, "Werk in uitvoering", 9_000.0, 500.0, points.last()),
                    ),
                portals = emptyList(),
                jams =
                    listOf(
                        JamStretch(6_850.0, 8_000.0, 20, jam = true, delaySeconds = 250),
                        JamStretch(1_000.0, 1_200.0, 60, jam = false, delaySeconds = 10),
                    ),
            )
        val all = delayMarks(route, along)
        val marks = all.filterIsInstance<MapMark.Report>()
        assertEquals(listOf("File +4 min", "Werk in uitvoering · 500 m"), marks.map { it.hazard.label })
        assertEquals(5.1, marks.first().point.lon, 0.001)
        // The roadworks also as a line over their 500 m on the route.
        val stretch = all.filterIsInstance<MapMark.Stretch>().single()
        assertEquals(500.0, stretch.points.zipWithNext { x, y -> x.distanceTo(y) }.sum(), 1.0)
    }

    @Test
    fun `cameras and a section with its end on the route, unless kept off the map`() {
        val camera =
            RouteReport(
                RoadReport(
                    "f",
                    ReportType.SPEED_CAMERA,
                    null,
                    GeoPoint(52.0, 5.05),
                    90.0,
                    source = "ndw",
                    limitKmh = 80,
                ),
                3_400.0,
            )
        val section =
            RouteReport(
                RoadReport(
                    "t",
                    ReportType.AVERAGE_SPEED_CHECK,
                    null,
                    GeoPoint(52.0, 5.1),
                    90.0,
                    source = "ndw",
                    limitKmh = 100,
                ),
                6_850.0,
                11_050.0,
            )
        val marks = enforcementMarks(route, listOf(camera, section), WarningPrefs())
        assertEquals(
            listOf("Flitser", "Trajectcontrole · 4,2 km", "Einde trajectcontrole"),
            marks.filterIsInstance<MapMark.Report>().map { it.hazard.label },
        )
        assertEquals(1, marks.filterIsInstance<MapMark.Stretch>().size)
        val noCameras =
            WarningPrefs().with(ReportType.SPEED_CAMERA, WarningPrefs()[ReportType.SPEED_CAMERA].copy(onMap = false))
        assertEquals(3, enforcementMarks(route, listOf(camera, section), noCameras).size)
    }
}
