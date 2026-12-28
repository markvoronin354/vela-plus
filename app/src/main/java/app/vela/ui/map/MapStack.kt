package app.vela.ui.map

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.vela.reports.ReportMapButton
import app.vela.reports.Reports
import app.vela.ui.BottomSearch
import app.vela.ui.ForkOptions
import app.vela.ui.LayersButton
import app.vela.ui.ParkingButton

/** Fork: the browse map's buttons, one column up from the bottom corner. Each has a switch, and the
 *  ones above close up over one that is off. */
internal object MapStack {
    enum class Spot { LOCATE, PARKING, REPORT, LAYERS, ZOOM }

    /** How far [spot]'s lower edge sits over the bottom, given the buttons that show. */
    fun bottom(spot: Spot, shown: Set<Spot>): Dp {
        var y = 16.dp
        for (s in Spot.entries) {
            if (s == spot) break
            if (s in shown) y += 60.dp // a 48 dp button and 12
        }
        return y
    }

    /** The same for what is switched on now. A saved parking spot keeps its button. */
    fun at(spot: Spot, parked: Boolean): Dp = bottom(
        spot,
        buildSet {
            if (ForkOptions.mapLocate.on.value) add(Spot.LOCATE)
            if (ParkingButton.on.value || parked) add(Spot.PARKING)
            if (Reports.onMap()) add(Spot.REPORT)
            if (LayersButton.on.value) add(Spot.LAYERS)
        },
    )
}

/** The report and layers buttons of the column; MapScreen draws the other two itself. */
@Composable
internal fun BoxScope.MapStackTop(state: MapUiState, vm: MapViewModel, dark: Boolean, lift: Dp) {
    val parked = state.parkingSpot != null
    ReportMapButton(dark, lift + MapStack.at(MapStack.Spot.REPORT, parked))
    if (LayersButton.on.value && !state.replaying) {
        LayersCorner(vm, dark, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = lift + MapStack.at(MapStack.Spot.LAYERS, parked)))
    }
}

/** The layers button over a low place sheet, above the locate button that rides there too. */
@Composable
internal fun BoxScope.LayersOverSheet(vm: MapViewModel, dark: Boolean, edge: SheetEdge) {
    if (!LayersButton.on.value) return
    LayersCorner(
        vm, dark,
        Modifier.align(Alignment.TopEnd).offset {
            val up = (if (BottomSearch.active.value) 80.dp else 16.dp) + (if (ForkOptions.mapLocate.on.value) 60.dp else 0.dp) + 48.dp
            IntOffset(-20.dp.roundToPx(), edge.top.value - up.roundToPx())
        },
    )
}
