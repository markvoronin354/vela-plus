package app.vela.ui

import androidx.compose.ui.unit.Density
import app.vela.ui.map.MapUiState
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomSearchTest {
    @After fun reset() { BottomSearch.on.value = true; DrivingMode.on.value = false }

    @Test fun `first child is lowest`() {
        val out = IntArray(3)
        with(BottomSearch.upward) { Density(1f).arrange(100, intArrayOf(20, 30, 10), out) }
        assertArrayEquals(intArrayOf(80, 50, 40), out)
    }

    @Test fun `bare map keeps the bar at the bottom unless switched off`() {
        assertTrue(BottomSearch.at(MapUiState(), false))
        BottomSearch.on.value = false
        assertFalse(BottomSearch.at(MapUiState(), false))
    }

    @Test fun `directions keep the endpoints card at the top but search from the bottom`() {
        val s = MapUiState(directionsOpen = true)
        assertFalse(BottomSearch.at(s, false))
        assertTrue(BottomSearch.at(s, true))
    }

    @Test fun `whatever owns the bottom edge sends the bar back up`() {
        assertFalse(BottomSearch.at(MapUiState(navigating = true), false))
        assertFalse(BottomSearch.at(MapUiState(streetViewLoading = true), false))
        DrivingMode.on.value = true
        assertFalse(BottomSearch.at(MapUiState(), false))
    }
}
