package app.vela.ui.nav

import android.content.Context
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.vela.ui.LockScreenNav
import app.vela.ui.NavRefreshRate
import app.vela.ui.PipMode
import app.vela.ui.map.MapUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Fork: the power saving screen of a drive (Settings > Navigation), laid out as Google Maps' own:
 * a black map with the route ([NavSaverMap]) and the turn and the trip on it ([NavSaverScreen]).
 * It opens from the moon button, when the screen is turned off and on, or after [idleS] without a
 * touch. With [nearTurns] the map comes back as a turn nears and the black screen after it. A tap
 * or a key ends it.
 */
object NavSaver {
    val IDLE_CHOICES = listOf(0, 15, 30, 60, 120)

    val on = mutableStateOf(true)
    val button = mutableStateOf(true)
    val idleS = mutableIntStateOf(0)
    val nearTurns = mutableStateOf(false)
    val speed = mutableStateOf(false)

    private val active = mutableStateOf(false)
    /** The black screen is up. Not in the small picture-in-picture map. */
    val showing: Boolean get() = active.value && !PipMode.active.value

    private var driving = false
    private var near = -1
    /** The map is back only for the turn ahead. */
    private var lent = false
    private var touchedAt = 0L

    fun open() {
        if (!on.value || !driving) return
        lent = false
        active.value = true
    }

    fun end() {
        active.value = false
        touched()
    }

    /** A touch or a key: the wait starts again, and a map lent for a turn stays. */
    fun touched(now: Long = SystemClock.elapsedRealtime()) {
        touchedAt = now
        lent = false
    }

    /** The drive as it is now: whether it runs, and the step whose turn is near, or -1. */
    internal fun drive(running: Boolean, nearStep: Int) {
        if (running && !driving) touched()
        driving = running
        val was = near
        near = nearStep
        when {
            !running -> { active.value = false; lent = false }
            nearStep >= 0 && nearStep != was && nearTurns.value && active.value -> { active.value = false; lent = true }
            nearStep < 0 && lent -> open()
        }
    }

    /** Once a second while the app is in front. No turn is covered up by the wait running out. */
    internal fun tick(now: Long) {
        val wait = idleS.intValue
        if (wait > 0 && !active.value && !(nearTurns.value && near >= 0) && now - touchedAt >= wait * 1000L) open()
    }

    fun host(activity: ComponentActivity, state: Flow<MapUiState>) {
        val drives = state.map { s ->
            val running = s.navigating && !s.navPaused && !s.nav.arrived
            val close = running && LockScreenNav.turnNear(s.nav.distanceToNextManeuver, s.nav.remainingDistance, s.nav.remainingDuration)
            running to (if (close) s.nav.stepIndex else -1)
        }.distinctUntilChanged()
        activity.lifecycleScope.launch { state.map { NavSaverMap.turnsOf(it) }.distinctUntilChanged().collect { NavSaverMap.turns.value = it } }
        activity.lifecycleScope.launch { drives.collect { (running, step) -> drive(running, step) } }
        activity.lifecycleScope.launch {
            combine(
                state.map { it.navigating }.distinctUntilChanged(),
                snapshotFlow { listOf(false, true).map { NavRefreshRate.want(NavRefreshRate.hz.intValue, it, showing, app.vela.ui.ForkOptions.fastScreen.on.value, NavRefreshRate.blackHz.intValue) } },
            ) { nav, (idle, drive) -> if (nav) drive else idle }.distinctUntilChanged().collect { want ->
                runCatching { NavRefreshRate.apply(activity, want) }
                    .onFailure { android.util.Log.w("VelaNavRate", "window rate failed", it) }
            }
        }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                touched()
                while (true) { delay(1000); tick(SystemClock.elapsedRealtime()) }
            }
        }
    }

    fun init(context: Context) {
        val p = prefs(context)
        on.value = p.getBoolean(ON, true)
        button.value = p.getBoolean(BUTTON, true)
        idleS.intValue = p.getInt(IDLE, 0)
        nearTurns.value = p.getBoolean(NEAR, false)
        speed.value = p.getBoolean(SPEED, false)
    }

    fun setOn(c: Context, v: Boolean) { on.value = v; if (!v) end(); put(c, ON, v) }
    fun setButton(c: Context, v: Boolean) { button.value = v; put(c, BUTTON, v) }
    fun setNearTurns(c: Context, v: Boolean) { nearTurns.value = v; put(c, NEAR, v) }
    fun setSpeed(c: Context, v: Boolean) { speed.value = v; put(c, SPEED, v) }
    fun setIdle(c: Context, v: Int) { idleS.intValue = v; prefs(c).edit().putInt(IDLE, v).apply() }

    private fun put(c: Context, key: String, v: Boolean) = prefs(c).edit().putBoolean(key, v).apply()
    private fun prefs(c: Context) = c.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)
    private const val ON = "nav_saver_on"
    private const val BUTTON = "nav_saver_button"
    private const val IDLE = "nav_saver_idle_s"
    private const val NEAR = "nav_saver_near_turns"
    private const val SPEED = "nav_saver_speed"
}
