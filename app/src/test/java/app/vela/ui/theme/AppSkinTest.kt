package app.vela.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import app.vela.ui.place.BadgeContrast.ratio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSkinTest {
    private fun readable(what: String, ink: Color, on: Color, min: Float = 4.5f) {
        val r = ratio(ink.compositeOver(on), on)
        assertTrue("$what is $r to 1", r >= min)
    }

    @Test fun `text reads on every theme`() {
        for (s in AppSkin.all) for (dark in listOf(false, true)) {
            val name = "${s.key} dark=$dark"
            readable("$name sheet ink", s.ink.of(dark), s.sheet.of(dark), 7f)
            readable("$name sheet dim", s.dim.of(dark), s.sheet.of(dark))
            readable("$name row dim", s.dim.of(dark), s.row.of(dark))
            readable("$name button", s.buttonInk.of(dark), s.button.of(dark))
            readable("$name banner", Color.White, s.banner.of(dark))
            readable("$name then", Color.White, s.then.of(dark))
            val c = if (dark) s.dark else s.light
            readable("$name surface", c.onSurface, c.surfaceContainer, 7f)
            readable("$name primary", c.onPrimary, c.primary, 4f)
            readable("$name primary container", c.onPrimaryContainer, c.primaryContainer)
            readable("$name secondary container", c.onSecondaryContainer, c.secondaryContainer)
        }
    }

    @Test fun `an unknown or missing key is Vela`() {
        assertSame(AppSkin.VELA, AppSkin.from(null))
        assertSame(AppSkin.VELA, AppSkin.from("later"))
        for (s in AppSkin.all) assertSame(s, AppSkin.from(s.key))
        assertEquals(AppSkin.all.size, AppSkin.all.map { it.key }.toSet().size)
    }
}
