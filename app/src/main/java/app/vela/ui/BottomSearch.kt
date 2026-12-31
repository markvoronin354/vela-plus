package app.vela.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.vela.ui.map.MapUiState
import app.vela.ui.map.SheetEdge

/**
 * Fork: the search bar at the bottom of the map, in thumb reach (Settings > Map). The category
 * chips sit over it, an open search page grows upward from it and it rests on top of an open
 * sheet. Whatever else owns the bottom edge (driving mode, a drawing, an import to save, Street
 * View) sends it back to the top, where Vela has it.
 */
object BottomSearch {
    val on = mutableStateOf(true)

    /** The bar is at the bottom right now: what hangs under it at the top moves up. */
    internal val active = mutableStateOf(false)

    /** The results sheet's top edge, as [SheetEdge] follows the place sheet's. */
    internal val results = SheetEdge()

    /** Copies of the chrome on screen that lift themselves over the keyboard. Main thread only. */
    private var keyboardOwners = 0

    fun init(context: Context) { on.value = prefs(context).getBoolean(KEY, true) }

    fun set(context: Context, value: Boolean) {
        on.value = value
        prefs(context).edit().putBoolean(KEY, value).apply()
    }

    internal fun at(s: MapUiState, searchOpen: Boolean): Boolean =
        on.value && !DrivingMode.on.value && !s.navigating && !s.replaying && !s.arrived && !s.showSteps &&
            s.drawing == null && s.pendingImport == null && s.streetView == null && !s.streetViewLoading &&
            (!s.directionsOpen || searchOpen)

    /** How far the map's bottom buttons and credits rise to clear the bar and the chips. */
    @Composable
    internal fun lift(s: MapUiState, searchOpen: Boolean, landscape: Boolean): Dp = when {
        !at(s, searchOpen) -> 0.dp
        landscape || s.results.isNotEmpty() || s.selected != null ||
            CategoryChipsPref.mode.value == CategoryChipsPref.Mode.HIDDEN -> BAR_LIFT
        else -> BAR_LIFT + CHIPS_LIFT
    }

    /** The same for a card that stands alone at the bottom of the bare map. */
    @Composable
    internal fun cardLift(): Dp = if (active.value) BAR_LIFT + CHIPS_LIFT else 0.dp

    /** The top chrome column's place: the status bar inset, and at the bottom the keyboard's or
     *  navigation bar's, raised onto the open sheet. Read in layout, so a drag recomposes nothing. */
    @Composable
    internal fun Modifier.searchPlace(s: MapUiState, searchOpen: Boolean, pickingResults: Boolean, place: SheetEdge): Modifier {
        val bottom = at(s, searchOpen)
        val activity = LocalContext.current.activity()
        SideEffect { active.value = bottom }
        // The insets lift the bar over the keyboard; the system must not pan the window as well.
        // Counted: a copy of the chrome leaving in a transition must not reset the mode under the
        // one that stays. The mode lasts only because the manifest declares one: see MainActivity there.
        val ownKeyboard = bottom && (searchOpen || s.selected == null)
        DisposableEffect(ownKeyboard, activity) {
            if (!ownKeyboard) return@DisposableEffect onDispose {}
            keyboardOwners++
            @Suppress("DEPRECATION")
            activity?.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            onDispose {
                if (--keyboardOwners == 0) activity?.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
            }
        }
        if (!bottom) return statusBarsPadding()
        val nav = WindowInsets.navigationBars
        val view = LocalView.current
        val onSheet = !searchOpen || pickingResults
        return offset {
            val top = when {
                !onSheet -> 0
                place.shown.value -> place.top.value
                results.shown.value -> results.top.value
                else -> 0
            }
            val h = view.height // the real window: the configured height can leave the system bars out
            val lift = if (top <= 0 || h <= 0) 0 else (h - top - nav.getBottom(this) + SHEET_GAP.roundToPx()).coerceAtLeast(0)
            IntOffset(0, -lift)
        }.statusBarsPadding().windowInsetsPadding(nav.union(WindowInsets.ime))
    }

    /** First child lowest: the bar at the bottom, what it leads to above it. */
    internal val upward: Arrangement.Vertical = object : Arrangement.Vertical {
        override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
            var y = totalSize
            sizes.forEachIndexed { i, h -> y -= h; outPositions[i] = y }
        }
    }

    internal fun arrangement(bottom: Boolean): Arrangement.Vertical = if (bottom) upward else Arrangement.Top

    /** The bar with its margins. */
    private val BAR_LIFT = 64.dp
    /** The chip row over it. */
    private val CHIPS_LIFT = 50.dp
    /** The column's own 12 dp padding is the gap over a sheet; this trims it. */
    private val SHEET_GAP = (-4).dp

    private tailrec fun Context.activity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

    private fun prefs(c: Context) = c.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)
    private const val KEY = "bottom_search_on"
}
