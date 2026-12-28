package app.vela.ui.map

import app.vela.core.model.LatLng
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutChipsTest {
    private val home = LatLng(38.5449, -121.7405)

    @Test fun hiddenWhileThereOrUnset() {
        assertFalse(ShortcutChips.shows(home, home))
        assertFalse(ShortcutChips.shows(home, LatLng(38.5458, -121.7405))) // 100 m
        assertFalse(ShortcutChips.shows(null, home))
    }

    @Test fun shownElsewhereAndWithNoLocation() {
        assertTrue(ShortcutChips.shows(home, LatLng(38.5479, -121.7405))) // 330 m
        assertTrue(ShortcutChips.shows(home, null))
    }
}
