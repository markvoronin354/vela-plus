package app.vela.ui.nav

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp

/**
 * The "Then" tab is as wide as its text, unless its right edge would land within [corner] of the
 * card's: there the card's rounded corner curves away above it and leaves a notch, so the tab takes
 * the card's whole width instead (and the card squares that corner off).
 */
internal fun Modifier.thenTabWidth(corner: Dp): Modifier = layout { measurable, constraints ->
    val max = constraints.maxWidth
    val spans = constraints.hasBoundedWidth &&
        measurable.maxIntrinsicWidth(constraints.maxHeight) > max - corner.roundToPx()
    val placeable = measurable.measure(if (spans) constraints.copy(minWidth = max) else constraints)
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}
