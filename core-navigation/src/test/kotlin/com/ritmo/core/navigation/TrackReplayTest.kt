package com.ritmo.core.navigation

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackReplayTest {
    private val gpx =
        """
        <?xml version="1.0"?>
        <gpx version="1.1"><trk><trkseg>
          <trkpt lat="52.0000" lon="5.0000"><time>2026-12-07T08:00:00Z</time></trkpt>
          <trkpt lat="52.0010" lon="5.0000"><time>2026-12-07T08:00:10Z</time></trkpt>
          <trkpt lon="5.0000" lat="52.0020"/>
        </trkseg></trk></gpx>
        """.trimIndent()

    @Test
    fun `gpx track points with and without time are read`() {
        val points = TrackReplay.parseGpx(gpx)
        assertEquals(3, points.size)
        assertEquals(52.001, points[1].point.lat, 1e-9)
        assertEquals(1_796_630_410_000L, points[1].epochMillis)
        assertNull(points[2].epochMillis)
    }

    @Test
    fun `replay derives speed from the recorded times`() =
        runTest {
            val fixes = TrackReplay(TrackReplay.parseGpx(gpx), speedUp = 10.0).fixes().toList()
            assertEquals(3, fixes.size)
            // 111 m in 10 s.
            assertEquals(11.1, fixes[1].speedMps, 0.1)
            assertEquals(0.0, fixes[0].bearing!!, 0.5)
        }
}
