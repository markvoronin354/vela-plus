package app.vela.core.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlongCatchUpTest {
    @Test fun `one fix ahead is noise`() {
        val c = AlongCatchUp()
        assertFalse(c.due(17.0))
        assertFalse(c.due(2.0))
        assertFalse(c.due(17.0))
    }

    @Test fun `two in a row are the car`() {
        val c = AlongCatchUp()
        assertFalse(c.due(17.0))
        assertTrue(c.due(16.0))
        assertFalse(c.due(9.0)) // starts over
    }

    @Test fun `fixes behind or close never move it`() {
        val c = AlongCatchUp()
        repeat(5) { assertFalse(c.due(-20.0)); assertFalse(c.due(7.9)) }
    }

    /** The recorded case: 9.9 m accuracy, the position 17 m ahead at once, then a steady 11 m/s. */
    @Test fun `a jump closes on the second fix, not over seconds`() {
        fun gapAfter(fixes: Int, catchUp: AlongCatchUp?): Double {
            val f = AlongRouteFilter().apply { reseed(0.0, 9.9f) }
            repeat(20) { i -> f.predict(11.0, 1.0); f.update(11.0 * (i + 1), 9.9f) }
            var car = 220.0 + 17.0
            repeat(fixes) {
                f.predict(11.0, 1.0); car += 11.0
                if (catchUp?.due(car - f.alongM) == true) f.reseed(car, 9.9f) else f.update(car, 9.9f)
            }
            return car - f.alongM
        }
        assertTrue(gapAfter(2, null) > 10.0)
        assertEquals(0.0, gapAfter(2, AlongCatchUp()), 0.01)
    }
}
