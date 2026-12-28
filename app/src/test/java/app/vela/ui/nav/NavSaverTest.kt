package app.vela.ui.nav

import app.vela.ui.NavRefreshRate
import app.vela.ui.map.HeatCap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NavSaverTest {
    @Before fun drive() { reset(); NavSaver.drive(true, -1); NavSaver.touched(0) }
    @After fun reset() {
        NavSaver.on.value = true; NavSaver.nearTurns.value = false; NavSaver.idleS.intValue = 0
        NavSaver.drive(false, -1)
    }

    @Test fun `opens only in a drive with the switch on`() {
        NavSaver.on.value = false; NavSaver.open(); assertFalse(NavSaver.showing)
        NavSaver.on.value = true; NavSaver.open(); assertTrue(NavSaver.showing)
        NavSaver.drive(false, -1); assertFalse(NavSaver.showing)
        NavSaver.open(); assertFalse(NavSaver.showing)
    }

    @Test fun `opens after the chosen wait without a touch`() {
        NavSaver.tick(1_000_000); assertFalse(NavSaver.showing)
        NavSaver.idleS.intValue = 30
        NavSaver.tick(29_000); assertFalse(NavSaver.showing)
        NavSaver.touched(20_000)
        NavSaver.tick(31_000); assertFalse(NavSaver.showing)
        NavSaver.tick(50_000); assertTrue(NavSaver.showing)
    }

    @Test fun `gives the map back for a turn and returns after it`() {
        NavSaver.nearTurns.value = true
        NavSaver.open()
        NavSaver.drive(true, 3); assertFalse(NavSaver.showing)
        NavSaver.drive(true, 4); assertFalse(NavSaver.showing)
        NavSaver.drive(true, -1); assertTrue(NavSaver.showing)
    }

    @Test fun `a touch near the turn keeps the map`() {
        NavSaver.nearTurns.value = true
        NavSaver.open()
        NavSaver.drive(true, 3)
        NavSaver.touched(0)
        NavSaver.drive(true, -1); assertFalse(NavSaver.showing)
    }

    @Test fun `turns leave the black screen up by default`() {
        NavSaver.open(); NavSaver.drive(true, 3); assertTrue(NavSaver.showing)
    }

    @Test fun `rates`() {
        assertEquals(0, NavRefreshRate.want(60, driving = false, black = false))
        assertEquals(60, NavRefreshRate.want(60, driving = true, black = false))
        assertEquals(30, NavRefreshRate.want(0, driving = true, black = true))
        assertEquals(60, NavRefreshRate.want(60, driving = true, black = false, fast = true))
        assertEquals(30, NavRefreshRate.want(0, driving = true, black = true, fast = true))
        assertEquals(30, NavRefreshRate.want(120, driving = true, black = true))
        assertEquals(24, NavRefreshRate.want(120, driving = true, black = true, blackChosen = 24))
        assertEquals(60, NavRefreshRate.want(24, driving = true, black = true, blackChosen = 60))
        assertEquals(120, NavRefreshRate.want(120, driving = true, black = false, blackChosen = 24))
        assertEquals(HeatCap.UNCAPPED, NavRefreshRate.mapFps(0))
        assertEquals(15, NavRefreshRate.mapFps(15))
        assertEquals(NavRefreshRate.FASTEST, NavRefreshRate.want(0, driving = false, black = false, fast = true))
        assertEquals(NavRefreshRate.FASTEST, NavRefreshRate.want(0, driving = true, black = false, fast = true))
    }

    @Test fun `the black screen's map draws at its chosen rate`() {
        assertEquals(NavSaverMap.FPS, NavRefreshRate.blackFps(0))
        assertEquals(24, NavRefreshRate.blackFps(24))
        assertEquals(60, NavRefreshRate.blackFps(60))
    }

    @Test fun `only rates the screen has can be picked`() {
        val adaptive = setOf(120, 80, 60, 48, 40, 34, 30, 27, 24, 22, 20)
        assertEquals(listOf(0, 120, 80, 60, 48, 40, 30, 24, 20), NavRefreshRate.CHOICES.filter { NavRefreshRate.available(it, adaptive) })
        assertEquals(listOf(0, 60), NavRefreshRate.CHOICES.filter { NavRefreshRate.available(it, setOf(60)) })
        assertEquals(NavRefreshRate.CHOICES, NavRefreshRate.CHOICES.filter { NavRefreshRate.available(it, emptySet()) })
    }
}
