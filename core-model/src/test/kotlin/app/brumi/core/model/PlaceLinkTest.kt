package app.brumi.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceLinkTest {
    @Test
    fun `geo uri with coordinates`() {
        assertEquals(LinkTarget.Point(GeoPoint(52.0907, 5.1214)), PlaceLink.parse("geo:52.0907,5.1214"))
        assertEquals(LinkTarget.Point(GeoPoint(52.0907, 5.1214)), PlaceLink.parse("geo:52.0907,5.1214?z=15"))
    }

    @Test
    fun `geo uri with query and label`() {
        assertEquals(
            LinkTarget.Point(GeoPoint(52.09, 5.12), "Dom"),
            PlaceLink.parse("geo:0,0?q=52.09,5.12(Dom)"),
        )
        assertEquals(LinkTarget.Query("Domplein 9 Utrecht"), PlaceLink.parse("geo:0,0?q=Domplein+9+Utrecht"))
        assertNull(PlaceLink.parse("geo:0,0"))
    }

    @Test
    fun `google navigation intent`() {
        assertEquals(
            LinkTarget.Query("Stationsplein 1, Amersfoort"),
            PlaceLink.parse("google.navigation:q=Stationsplein+1,+Amersfoort"),
        )
        assertEquals(LinkTarget.Point(GeoPoint(52.15, 5.38)), PlaceLink.parse("google.navigation:q=52.15,5.38&mode=d"))
    }

    @Test
    fun `google maps web links`() {
        assertEquals(
            LinkTarget.Point(GeoPoint(52.0907, 5.1214), "Domplein 9, Utrecht"),
            PlaceLink.parse(
                "https://www.google.com/maps/place/Domplein+9,+Utrecht/@52.09,5.12,17z/data=!3m1!4b1!4m6!3m5!3d52.0907!4d5.1214",
            ),
        )
        assertEquals(
            LinkTarget.Query("Jaarbeursplein 6 Utrecht"),
            PlaceLink.parse("https://maps.google.com/?q=Jaarbeursplein%206%20Utrecht"),
        )
        assertEquals(
            LinkTarget.Point(GeoPoint(51.44, 5.47)),
            PlaceLink.parse("https://www.google.com/maps/dir/?api=1&destination=51.44,5.47"),
        )
        assertEquals(
            LinkTarget.Point(GeoPoint(52.37, 4.89)),
            PlaceLink.parse("https://www.google.com/maps/@52.37,4.89,14z"),
        )
    }

    @Test
    fun `shared text with a link inside`() {
        assertEquals(
            LinkTarget.Query("Utrecht Centraal"),
            PlaceLink.parse("Kijk hier: https://maps.google.com/?q=Utrecht+Centraal tot zo"),
        )
        assertEquals(LinkTarget.Query("Oudegracht 1, Utrecht"), PlaceLink.parse("Oudegracht 1, Utrecht\nTot straks"))
    }

    @Test
    fun `short links are recognised`() {
        assertTrue(PlaceLink.isShortLink("https://maps.app.goo.gl/AbCdEf123"))
        assertFalse(PlaceLink.isShortLink("https://www.google.com/maps/@52.37,4.89,14z"))
    }
}
