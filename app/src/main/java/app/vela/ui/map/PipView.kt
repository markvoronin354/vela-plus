package app.vela.ui.map

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import app.vela.ui.PipMode
import app.vela.ui.theme.AppSkin
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory

/**
 * Fork: a drive's picture-in-picture window as Google Maps draws it: a flat map from farther out,
 * a small arrow in the middle of what the bar leaves free, and the bar in the turn card's color.
 */
internal object PipView {
    private val on: Boolean get() = PipMode.active.value

    /** Top padding as a share of the map's height: the arrow sits (1 + this) / 2 of the way down. */
    private const val PAD = 0.2
    private const val ZOOM_STILL = 15.0
    private const val ZOOM_FAST = 14.0
    private const val FAST_MPS = 30f
    private const val PUCK_SCALE = 0.55f

    fun pad(full: Double): Double = if (on) PAD else full
    fun tilt(full: Double): Double = if (on) 0.0 else full
    fun zoom(full: Double, speedMps: Float): Double =
        if (on) ZOOM_STILL - (speedMps / FAST_MPS).coerceIn(0f, 1f) * (ZOOM_STILL - ZOOM_FAST) else full
    val puckScale: Float get() = if (on) PUCK_SCALE else 1f

    /** The map's height the camera was last placed for, negative in the small window. */
    private var placedFor = 0

    /** True once after the window went into or out of picture-in-picture or changed its height. A
     *  parked car sends no new place to aim at, so without this the arrow stays out of the window. */
    fun resized(mapHeightPx: Int): Boolean {
        val now = if (on) -mapHeightPx else mapHeightPx
        if (now == placedFor) return false
        placedFor = now
        return true
    }

    /** Takes the cross-street bubbles off the small window, noting them in [hidden] for the follow
     *  camera to show again. */
    fun hideBubbles(style: org.maplibre.android.maps.Style, ids: List<String>, hidden: MutableCollection<String>) {
        if (hidden.isNotEmpty()) return
        runCatching {
            for (id in ids) {
                val l = style.getLayer(id) ?: continue
                if (l.visibility.value == Property.NONE) continue
                l.setProperties(PropertyFactory.visibility(Property.NONE))
                hidden += id
            }
        }
        if (hidden.isEmpty()) hidden += "" // asked once per visit
    }

    fun barColor(dark: Boolean): Color = AppSkin.now.banner.of(dark)
    fun glyphColor(dark: Boolean): Color = AppSkin.now.then.of(dark)
}

/** The bar's headline on one line, narrowed to fit before it is cut, as Google's is. */
@Composable
internal fun PipHeadline(text: String) {
    var narrow by remember(text) { mutableFloatStateOf(1f) }
    Text(
        text,
        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, textGeometricTransform = TextGeometricTransform(scaleX = narrow)),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (it.hasVisualOverflow && narrow > 0.72f) narrow -= 0.07f },
    )
}
