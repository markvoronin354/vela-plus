package app.vela.ui.place

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.util.lerp
import app.vela.ui.rememberDpadFirstDevice
import kotlin.math.roundToInt

/**
 * Fork: the route picker's travel between its summary and its one-line bar. [open] is 1 at the
 * summary and 0 at the bar; the card's height and both contents' alpha follow it in the layout and
 * draw phases, so a drag moves the card with the finger and a tap glides it.
 */
@Stable
internal class MinimizeFold(private val minimized: MutableState<Boolean>) {
    val open = Animatable(if (minimized.value) 0f else 1f).apply { updateBounds(0f, 1f) }

    /** Whether the summary has been shown since the picker opened. */
    var opened by mutableStateOf(!minimized.value)

    /** The height between the two ends, measured once the summary is laid out. The first value is a
     *  guess for the first step of a drag up from a bar that has not been opened yet. */
    var travelPx = 700

    val showBar by derivedStateOf { minimized.value || open.value < 1f }
    val showFull by derivedStateOf { !minimized.value || open.value > 0f }

    suspend fun dragBy(dyPx: Float) {
        open.snapTo(open.value - dyPx / travelPx)
    }

    /** Glides to the end a release at [velocityPx] picks. False when the summary is fully open and
     *  the release belongs to the list below it. */
    suspend fun settle(velocityPx: Float, commitPx: Float): Boolean {
        if (open.value >= 1f) {
            minimized.value = false
            return false
        }
        val toBar = when {
            velocityPx > commitPx -> true
            velocityPx < -commitPx -> false
            // A quarter of the way from where it rested is enough.
            else -> open.value < if (minimized.value) 0.25f else 0.75f
        }
        minimized.value = toBar
        open.animateTo(if (toBar) 0f else 1f, SPEC, initialVelocity = -velocityPx / travelPx)
        return true
    }

    companion object {
        // The default threshold (0.01) would end the glide with a visible 1% jump.
        val SPEC = spring(Spring.DampingRatioNoBouncy, stiffness = 350f, visibilityThreshold = 0.001f)
    }
}

private var transitPanels = 0

/** The transit panel is up. Going from it to another mode keeps the picker open. */
@Composable
internal fun KeepRoutePickerOpen() = DisposableEffect(Unit) {
    transitPanels++
    onDispose { transitPanels-- }
}

/** The picker opens as the bar, except from the transit tab and on a device driven by keys, whose
 *  first focus is a mode tab. */
@Composable
internal fun rememberStartsMinimized(): MutableState<Boolean> {
    val keys = rememberDpadFirstDevice()
    return remember { mutableStateOf(!keys && transitPanels == 0) }
}

@Composable
internal fun rememberMinimizeFold(minimized: MutableState<Boolean>): MinimizeFold {
    val fold = remember { MinimizeFold(minimized) }
    LaunchedEffect(minimized.value) {
        if (!minimized.value) fold.opened = true
        val target = if (minimized.value) 0f else 1f
        // A release that already glides there keeps its velocity.
        if (fold.open.targetValue != target) fold.open.animateTo(target, MinimizeFold.SPEC)
    }
    return fold
}

/** Lays [bar] and [full] over each other at the height [fold] says. What overflows is cut by the
 *  card's own shape. A content that has faded out is not placed, so it takes no taps. */
@Composable
internal fun MinimizeFoldLayout(
    fold: MinimizeFold,
    bar: @Composable () -> Unit,
    full: @Composable ColumnScope.() -> Unit,
) {
    Layout(
        contents = listOf(
            { if (fold.showBar) Column(Modifier.fade { 1f - fold.open.value / BAR_GONE }) { bar() } },
            { if (fold.showFull) Column(Modifier.fade { (fold.open.value - FULL_GONE) / 0.5f }, content = full) },
        ),
    ) { (bars, fulls), constraints ->
        val b = bars.firstOrNull()?.measure(constraints)
        val f = fulls.firstOrNull()?.measure(constraints)
        val barH = b?.height ?: 0
        if (f != null) fold.travelPx = (f.height - barH).coerceAtLeast(1)
        val h = when {
            f == null -> barH
            b == null -> f.height
            else -> lerp(barH.toFloat(), f.height.toFloat(), fold.open.value).roundToInt()
        }
        layout(constraints.maxWidth, h) {
            if (b == null || fold.open.value > FULL_GONE) f?.place(0, 0)
            if (f == null || fold.open.value < BAR_GONE) b?.place(0, 0)
        }
    }
}

private const val BAR_GONE = 0.35f
private const val FULL_GONE = 0.15f

private fun Modifier.fade(alpha: () -> Float) = graphicsLayer {
    this.alpha = alpha().coerceIn(0f, 1f)
    compositingStrategy = CompositingStrategy.ModulateAlpha // no offscreen buffer, see SheetFold
}
