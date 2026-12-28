package app.vela.ui

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableIntStateOf
import app.vela.ui.map.HeatCap
import kotlin.math.abs

/**
 * Fork: a refresh rate of a drive's own (Settings > Navigation), to save battery on a long one.
 * The window asks for the screen's nearest rate that is no lower, and the map draws no faster than
 * the chosen rate, which is what goes below the slowest rate a screen has. The black screen
 * ([app.vela.ui.nav.NavSaver]) asks for [BLACK_HZ] at most. Android has the last word on the rate.
 */
object NavRefreshRate {
    /** 0 leaves the rate to the phone. */
    val CHOICES = listOf(0, 120, 60, 30, 15, 10)
    const val BLACK_HZ = 30
    /** Asks for the fastest rate the screen has. */
    const val FASTEST = 1000

    val hz = mutableIntStateOf(0)

    fun init(context: Context) { hz.intValue = prefs(context).getInt(KEY, 0).takeIf { it in CHOICES } ?: 0 }

    fun set(context: Context, value: Int) {
        hz.intValue = value
        prefs(context).edit().putInt(KEY, value).apply()
    }

    /** The rate to ask for now, 0 for none. */
    fun want(chosen: Int, driving: Boolean, black: Boolean, fast: Boolean = false): Int = when {
        !driving -> if (fast) FASTEST else 0
        black -> if (chosen > 0) minOf(chosen, BLACK_HZ) else BLACK_HZ
        chosen == 0 && fast -> FASTEST
        else -> chosen
    }

    /** Of a screen's [rates], the lowest that is no lower than [hz]; its fastest when none is. */
    fun nearest(rates: List<Float>, hz: Int): Float? = rates.filter { it > hz - 1f }.minOrNull() ?: rates.maxOrNull()

    /** The map's frame ceiling in a drive. */
    fun mapFps(chosen: Int = hz.intValue): Int = if (chosen > 0) chosen else HeatCap.UNCAPPED

    /** Gives [activity]'s window the rate for [want], or hands it back with 0. */
    fun apply(activity: Activity, want: Int) {
        val window = activity.window ?: return
        @Suppress("DEPRECATION") val display = activity.windowManager.defaultDisplay ?: return
        val now = display.mode
        val same = display.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
        val rate = if (want > 0) nearest(same.map { it.refreshRate }, want) else null
        val a = window.attributes
        val id = same.firstOrNull { rate != null && abs(it.refreshRate - rate) < 0.5f }?.modeId ?: 0
        if (a.preferredDisplayModeId == id && a.preferredRefreshRate == (rate ?: 0f)) return
        a.preferredDisplayModeId = id
        a.preferredRefreshRate = rate ?: 0f
        window.attributes = a
        Log.i("VelaNavRate", "want $want Hz, asked for ${rate ?: "the phone's own"}")
    }

    private fun prefs(c: Context) = c.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)
    private const val KEY = "nav_refresh_hz"
}
