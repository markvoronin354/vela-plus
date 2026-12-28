package app.vela.core

import app.vela.core.data.AppleMapsLink
import app.vela.core.data.MapLinkParser
import app.vela.core.data.ShortLinks
import app.vela.core.model.TravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleMapsLinkTest {
    @Test fun `named points, new and old`() {
        for (u in listOf(
            "https://maps.apple.com/place?coordinate=47.6097%2C-122.3422&name=Pike%20Place%20Market",
            "https://maps.apple.com/?q=Pike+Place+Market&ll=47.6097,-122.3422",
        )) {
            val l = MapLinkParser.parse(u)!!
            assertEquals("Pike Place Market", l.query)
            assertEquals(47.6097, l.lat!!, 1e-6)
            assertEquals(-122.3422, l.lng!!, 1e-6)
            assertTrue(l.pinned)
            assertFalse(l.directions)
        }
    }

    @Test fun `address with a point`() {
        val l = MapLinkParser.parse("http://maps.apple.com/?address=1+Main+St&ll=47.6,-122.3")!!
        assertEquals("1 Main St", l.query)
        assertFalse(l.pinned)
    }

    @Test fun searches() {
        val l = MapLinkParser.parse("https://maps.apple.com/search?query=coffee&center=47.6,-122.3")!!
        assertEquals("coffee", l.query)
        assertEquals(47.6, l.lat!!, 1e-6)
        assertFalse(l.pinned)
        assertEquals("coffee", MapLinkParser.parse("https://maps.apple.com/?q=coffee")!!.query)
        assertEquals("Joe, 1 Main St", MapLinkParser.parse("maps.apple.com/place?name=Joe&address=1%20Main%20St")!!.query)
    }

    @Test fun directions() {
        val old = MapLinkParser.parse("https://maps.apple.com/?saddr=Current+Location&daddr=47.6,-122.3&dirflg=w")!!
        assertTrue(old.directions); assertNull(old.origin); assertEquals(TravelMode.WALK, old.mode); assertEquals(47.6, old.lat!!, 1e-6)
        val new = MapLinkParser.parse("https://maps.apple.com/directions?source=A&destination=B&waypoint=C&mode=cycling")!!
        assertEquals("A", new.origin!!.query); assertEquals("B", new.query)
        assertEquals(TravelMode.BICYCLE, new.mode); assertEquals(listOf("C"), new.stops.map { it.query })
    }

    @Test fun `other addresses are not Apple's`() {
        assertNull(MapLinkParser.parse("https://maps.apple.com/"))
        assertNull(AppleMapsLink.parse("https://example.com/?u=maps.apple.com/?q=x"))
        assertFalse(AppleMapsLink.isLink("https://maps.apple.com.example.com/?q=x"))
        assertTrue(ShortLinks.isShortener("https://maps.apple/p/abc"))
        assertTrue(MapLinkParser.isShareLink("https://maps.apple/p/abc"))
        assertTrue(MapLinkParser.isMapsUrl("https://maps.apple.com/?q=coffee"))
    }
}
