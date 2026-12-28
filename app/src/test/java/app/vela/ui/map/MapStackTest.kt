package app.vela.ui.map

import androidx.compose.ui.unit.dp
import app.vela.ui.map.MapStack.Spot
import org.junit.Assert.assertEquals
import org.junit.Test

class MapStackTest {
    private val all = setOf(Spot.LOCATE, Spot.PARKING, Spot.REPORT, Spot.LAYERS)

    @Test fun everyButtonStandsClearOfTheOneBelow() {
        assertEquals(listOf(16.dp, 76.dp, 136.dp, 196.dp, 256.dp), Spot.entries.map { MapStack.bottom(it, all) })
    }

    @Test fun theRestCloseUpOverOneThatIsOff() {
        assertEquals(136.dp, MapStack.bottom(Spot.LAYERS, all - Spot.PARKING))
        assertEquals(16.dp, MapStack.bottom(Spot.PARKING, all - Spot.LOCATE))
        assertEquals(16.dp, MapStack.bottom(Spot.LAYERS, setOf(Spot.LAYERS)))
        assertEquals(16.dp, MapStack.bottom(Spot.ZOOM, emptySet()))
    }
}
