package app.vela.core.data

import app.vela.core.data.naming.StretchNamer.Named
import app.vela.core.data.naming.StretchNamer.Source
import app.vela.core.model.LatLng
import app.vela.core.model.Route
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FastRerouteTest {
    private val route = Route(listOf(LatLng(38.54, -121.74), LatLng(38.55, -121.74)), emptyList(), 1_100.0, 90.0, null)
    private val open = listOf(route)
    private val google = listOf(route.copy(distanceMeters = 1_200.0))
    private val matched = Named(emptyList(), Source.MATCHED)
    private val tiled = Named(emptyList(), Source.TILES)
    private val bare = Named(emptyList(), Source.BARE)

    private fun <T> timed(block: suspend () -> T): Pair<T, Long> = runBlocking {
        val t0 = System.currentTimeMillis()
        block() to System.currentTimeMillis() - t0
    }

    @Test fun `the open router in time is used`() = runBlocking {
        assertEquals(open, FastReroute.openOrGoogle(CompletableDeferred(open), CompletableDeferred(google), 100))
    }

    @Test fun `a late open router is left for google's route`() = runBlocking {
        assertEquals(emptyList<Route>(), FastReroute.openOrGoogle(CompletableDeferred(), CompletableDeferred(google), 50))
    }

    @Test fun `with google empty or failed the open router is waited for`() = runBlocking {
        val failed = CompletableDeferred<List<Route>>().also { it.completeExceptionally(java.io.IOException()) }
        for (g in listOf(CompletableDeferred(emptyList()), failed)) {
            val late = CompletableDeferred<List<Route>>()
            launch { delay(150); late.complete(open) }
            assertEquals(open, FastReroute.openOrGoogle(late, g, 50))
        }
    }

    @Test fun `with both late the first to answer decides`() = runBlocking {
        val o = CompletableDeferred<List<Route>>()
        launch { delay(120); o.complete(open) }
        assertEquals(open, FastReroute.openOrGoogle(o, CompletableDeferred(), 50))
        val g = CompletableDeferred<List<Route>>()
        launch { delay(120); g.complete(google) }
        assertEquals(emptyList<Route>(), FastReroute.openOrGoogle(CompletableDeferred(), g, 50))
    }

    @Test fun `a quick match is used`() {
        val (r, _) = timed { FastReroute.matchOrTiles({ matched }, { delay(200); tiled }, 100) }
        assertEquals(Source.MATCHED, r?.source)
    }

    @Test fun `a blocked matcher does not hold back the tiles' names`() {
        val (r, ms) = timed { FastReroute.matchOrTiles({ Thread.sleep(2_000); null }, { tiled }, 100) }
        assertEquals(Source.TILES, r?.source)
        assertTrue("took $ms ms", ms < 1_000)
    }

    @Test fun `a failed match goes to the tiles`() {
        val (r, _) = timed { FastReroute.matchOrTiles({ null }, { delay(30); tiled }, 100) }
        assertEquals(Source.TILES, r?.source)
        assertEquals(Source.TILES, timed { FastReroute.matchOrTiles({ error("down") }, { tiled }, 100) }.first?.source)
    }

    @Test fun `with no name on the tiles the matcher is waited for`() {
        assertEquals(Source.MATCHED, timed { FastReroute.matchOrTiles({ delay(200); matched }, { bare }, 50) }.first?.source)
        assertEquals(Source.BARE, timed { FastReroute.matchOrTiles({ delay(200); null }, { bare }, 50) }.first?.source)
    }

    @Test fun `a match without street names is merged with the tiles`() {
        val nameless = Named(emptyList(), Source.MATCHED, noEdges = true)
        val (r, _) = timed { FastReroute.matchOrTiles({ nameless }, { delay(30); tiled }, 100) { m, t -> if (t === tiled) m else bare } }
        assertTrue(r === nameless)
    }

    @Test fun `slow tiles lose to a match that lands meanwhile`() {
        val (r, ms) = timed { FastReroute.matchOrTiles({ delay(150); matched }, { delay(3_000); tiled }, 50) }
        assertEquals(Source.MATCHED, r?.source)
        assertTrue("took $ms ms", ms < 1_500)
    }
}
