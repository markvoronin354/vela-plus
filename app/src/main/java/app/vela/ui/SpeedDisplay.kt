package app.vela.ui

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/** Whether your speed and the posted limit show while driving, on the phone and on the car
 *  screen. ON by default (issue #625: some cars show both in the dash already). */
object SpeedDisplay {
    /** During navigation. */
    val on = mutableStateOf(true)
    /** Fork: moving with no route, and in driving mode. Starts as [on] was before the two were split. */
    val browseOn = mutableStateOf(true)
    val upcomingOn = mutableStateOf(false)
    val upcomingMeters = mutableStateOf(300)

    fun init(context: Context) {
        val p = prefs(context)
        on.value = p.getBoolean(KEY, true)
        browseOn.value = p.getBoolean(KEY_BROWSE, on.value) // fork
        upcomingOn.value = p.getBoolean(KEY_UPCOMING, false)
        upcomingMeters.value = p.getInt(KEY_UPCOMING_M, 300).coerceIn(100, 1000)
    }

    fun set(context: Context, value: Boolean) {
        on.value = value
        // Fork: the other choice is written too, or one never touched would follow this one at the next launch.
        prefs(context).edit().putBoolean(KEY, value).putBoolean(KEY_BROWSE, browseOn.value).apply()
    }

    /** Fork: the switch that applies now. */
    fun shown(navigating: Boolean): Boolean = if (navigating) on.value else browseOn.value

    fun setBrowse(context: Context, value: Boolean) {
        browseOn.value = value
        prefs(context).edit().putBoolean(KEY_BROWSE, value).apply()
    }

    fun setUpcoming(context: Context, value: Boolean) {
        upcomingOn.value = value
        prefs(context).edit().putBoolean(KEY_UPCOMING, value).apply()
    }

    fun setUpcomingMeters(context: Context, meters: Int) {
        val clamped = meters.coerceIn(100, 1000)
        upcomingMeters.value = clamped
        prefs(context).edit().putInt(KEY_UPCOMING_M, clamped).apply()
    }

    private fun prefs(c: Context) = c.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)
    private const val KEY = "speed_display"
    private const val KEY_BROWSE = "fork_speed_browse"
    private const val KEY_UPCOMING = "speed_upcoming_on"
    private const val KEY_UPCOMING_M = "speed_upcoming_m"
}
