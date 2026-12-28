package app.vela.ui.map

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ElevatedAssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.vela.core.model.LatLng
import app.vela.core.model.distanceTo
import app.vela.ui.dpadHighlight
import app.vela.ui.theme.isAppInDarkTheme

/** Fork: a chip over the map, in the colors, ring and shadow of the round map buttons. */
@Composable
internal fun MapChip(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val dark = isAppInDarkTheme()
    val ink = mapButtonInk(dark)
    ElevatedAssistChip(
        onClick = onClick,
        modifier = modifier.dpadHighlight(CircleShape),
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        shape = CircleShape,
        colors = AssistChipDefaults.elevatedAssistChipColors(
            containerColor = mapButtonColor(dark), labelColor = ink, leadingIconContentColor = ink,
        ),
        elevation = AssistChipDefaults.elevatedAssistChipElevation(elevation = 6.dp),
        border = mapButtonRing(dark),
    )
}

/** Fork: when the Home and Work chips show on the map. */
internal object ShortcutChips {
    /** Within this of the place counts as being there. */
    const val THERE_M = 200.0

    /** Set, and the user is somewhere else. With no location yet it shows. */
    fun shows(place: LatLng?, me: LatLng?): Boolean =
        place != null && (me == null || me.distanceTo(place) > THERE_M)
}
