package app.vela.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavCardHoldTest {
    @Test fun `a drive's first card is posted with Vela in front`() {
        assertTrue(NavCardHold.posts(new = true, changed = false, front = true))
    }

    @Test fun `a change waits while Vela is in front`() {
        assertFalse(NavCardHold.posts(new = false, changed = true, front = true))
        assertTrue(NavCardHold.posts(new = false, changed = true, front = false))
    }

    @Test fun `an unchanged card is not posted again`() {
        assertFalse(NavCardHold.posts(new = false, changed = false, front = false))
    }
}
