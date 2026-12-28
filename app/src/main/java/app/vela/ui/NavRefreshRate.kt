package app.vela.ui

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.Display
import androidx.compose.runtime.mutableIntStateOf
import app.vela.ui.map.HeatCap
import app.vela.ui.nav.NavSaverMap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Fork: a refresh rate of a drive's own (Settings > Navigation), to save battery on a long one.
 * The window asks for the chosen rate and the map draws no faster than it. Only rates the screen has
 * can be picked ([supported]). The black screen ([app.vela.ui.nav.NavSaver]) has a rate of its own
 * ([blackHz]), [BLACK_HZ] while none is chosen. Android has the last word on the rate.
 */
object NavRefreshRate {
    /** 0 leaves the rate to the phone. */
    val CHOICES = listOf(0, 144, 120, 90, 80, 72, 60, 48, 40, 30, 24, 20, 15, 10)
    const val BLACK_HZ = 30
    /** Asks for the fastest rate the screen has. */
    const val FASTEST = 1000

    val hz = mutableIntStateOf(0)
    val blackHz = mutableIntStateOf(0)

    fun init(context: Context) {
        hz.intValue = prefs(context).getInt(KEY, 0).takeIf { it in CHOICES } ?: 0
        blackHz.intValue = prefs(context).getInt(KEY_BLACK, 0).takeIf { it in CHOICES } ?: 0
    }

    fun set(context: Context, value: Int) {
        hz.intValue = value
        prefs(context).edit().putInt(KEY, value).apply()
    }

    fun setBlack(context: Context, value: Int) {
        blackHz.intValue = value
        prefs(context).edit().putInt(KEY_BLACK, value).apply()
    }

    /** The rate to ask for now, 0 for none. */
    fun want(chosen: Int, driving: Boolean, black: Boolean, fast: Boolean = false, blackChosen: Int = 0): Int = when {
        !driving -> if (fast) FASTEST else 0
        black -> if (blackChosen > 0) blackChosen else BLACK_HZ
        chosen == 0 && fast -> FASTEST
        else -> chosen
    }

    /** The map's frame ceiling in a drive. */
    fun mapFps(chosen: Int = hz.intValue): Int = if (chosen > 0) chosen else HeatCap.UNCAPPED

    /** The black screen's map: its chosen rate, or [NavSaverMap.FPS] while none is chosen. */
    fun blackFps(chosen: Int = blackHz.intValue): Int = if (chosen > 0) chosen else NavSaverMap.FPS

    /** Whether a screen with [rates] can run at [hz]. Automatic, and a screen that tells nothing, are always open. */
    fun available(hz: Int, rates: Set<Int>): Boolean = hz == 0 || rates.isEmpty() || rates.any { abs(it - hz) <= 1 }

    /**
     * The rates the screen has at its current size, empty if unknown. An adaptive screen lists only its
     * top rates as modes (120 and 60) and the steps below them, 30 and 24 for two, as refresh rates.
     */
    fun supported(context: Context): Set<Int> = runCatching {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val rates = modes(display).map { it.refreshRate.roundToInt() }.toMutableSet()
        if (Build.VERSION.SDK_INT >= 36 && display.hasArrSupport()) {
            @Suppress("DEPRECATION") display.supportedRefreshRates.forEach { rates.add(it.roundToInt()) }
        }
        rates
    }.getOrDefault(emptySet())

    private fun modes(display: Display): List<Display.Mode> {
        val now = display.mode
        return display.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
    }

    /**
     * Gives [activity]'s window the rate for [want], or hands it back with 0. The rate itself is asked
     * for even when no mode has it, which is how an adaptive screen is sent below its slowest mode.
     */
    fun apply(activity: Activity, want: Int) {
        val window = activity.window ?: return
        @Suppress("DEPRECATION") val display = activity.windowManager.defaultDisplay ?: return
        val modes = modes(display)
        val mode = when (want) {
            0 -> null
            FASTEST -> modes.maxByOrNull { it.refreshRate }
            else -> modes.filter { abs(it.refreshRate - want) < 1f }.minByOrNull { abs(it.refreshRate - want) }
        }
        val rate = mode?.refreshRate ?: if (want == FASTEST) 0f else want.toFloat()
        val id = mode?.modeId ?: 0
        val a = window.attributes
        if (a.preferredDisplayModeId == id && a.preferredRefreshRate == rate) return
        a.preferredDisplayModeId = id
        a.preferredRefreshRate = rate
        window.attributes = a
        Log.i("VelaNavRate", "want $want Hz, asked for $rate, mode $id")
    }

    private fun prefs(c: Context) = c.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)
    private const val KEY = "nav_refresh_hz"
    private const val KEY_BLACK = "nav_saver_refresh_hz"
}
