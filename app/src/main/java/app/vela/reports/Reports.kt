package app.vela.reports

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.vela.R
import app.vela.ui.ForkOptions
import app.vela.ui.GoogleFree
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Road reports (fork): the sheet, the seconds to undo, and the send through Google Maps ([MapsBridge]).
 * Practice mode, on until switched off, does everything except the send.
 */
@SuppressLint("NewApi") // nothing here runs unless MapsBridge.supported()
internal object Reports {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val bridge by lazy { MapsBridge(app) }

    var practice by mutableStateOf(true); private set
    /** The types Maps offered last time, so the sheet does not rearrange itself under a finger. */
    var offered by mutableStateOf(emptySet<String>()); private set
    var sheet by mutableStateOf(false); private set
    var state by mutableStateOf<MapsBridge.State?>(null); private set
    /** The strip over the map: a report about to go, then how it went. */
    var strip by mutableStateOf<Strip?>(null); private set

    data class Strip(val kind: ReportKind, val secondsLeft: Int = 0, val result: ReportResult? = null, val practice: Boolean)

    private var supported by mutableStateOf(false)
    private var checking: Job? = null
    private var sending: Job? = null

    fun init(context: Context) {
        app = context.applicationContext
        practice = prefs().getBoolean("fork_report_practice", true)
        offered = prefs().getStringSet("fork_report_types", null).orEmpty()
        supported = MapsBridge.supported(app)
    }

    /** Whether a report can go out, so a button for it may show. */
    fun shown(): Boolean = supported && !GoogleFree.on.value
    fun onMap(): Boolean = shown() && ForkOptions.mapReport.on.value
    fun possible(): Boolean = supported

    fun choosePractice(on: Boolean) { practice = on; prefs().edit().putBoolean("fork_report_practice", on).apply() }

    fun open() {
        if (sending?.isActive == true) return
        strip = null
        sheet = true
        check()
    }

    fun close() {
        if (!sheet) return // already sliding away
        sheet = false
        if (sending?.isActive != true) letGo()
    }

    /** Wakes Maps and learns what it offers. */
    fun check() {
        if (!supported || checking?.isActive == true) return
        state = null
        checking = scope.launch {
            val got = bridge.ready()
            state = got
            if (got is MapsBridge.State.Ready && got.types.toSet() != offered) {
                offered = got.types.toSet()
                prefs().edit().putStringSet("fork_report_types", offered).apply()
            }
        }
    }

    /** Leaves the settings page's check, or a closed sheet: Maps may go back to sleep. */
    fun letGo() {
        checking?.cancel()
        bridge.release()
    }

    fun report(kind: ReportKind) {
        if (!sheet || sending?.isActive == true) return // a tap on a sheet sliding away reports nothing
        val rehearse = practice // as it stood at the tap
        sheet = false
        sending = scope.launch {
            try {
                val at = async { locate() } // where the tap was made, not where the countdown ends
                for (left in UNDO_SECONDS downTo 1) {
                    strip = Strip(kind, left, practice = rehearse)
                    delay(1_000)
                }
                strip = Strip(kind, practice = rehearse)
                checking?.join()
                val fix = at.await()
                val result = when {
                    fix == null -> ReportResult.BAD_LOCATION
                    state !is MapsBridge.State.Ready -> ReportResult.NOT_READY
                    else -> bridge.send(ReportRequest(kind.type, fix, real = !rehearse))
                }
                strip = Strip(kind, result = result, practice = rehearse)
            } finally {
                letGo()
            }
            val shown = strip
            delay(6_000)
            if (strip === shown) strip = null
        }
    }

    /** Takes back a report still counting down, or puts the result away. */
    fun dismiss() {
        val s = strip ?: return
        if (s.result == null && s.secondsLeft == 0) return // already handed over
        sending?.cancel()
        strip = null
    }

    /** The phone's own position, never a simulated one. */
    @SuppressLint("MissingPermission")
    private suspend fun locate(): Fix? {
        if (app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val manager = app.getSystemService(LocationManager::class.java)
        val last = manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.filter(::good).maxByOrNull { it.elapsedRealtimeNanos }
        val found = last ?: withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine { c ->
                val stop = CancellationSignal()
                c.invokeOnCancellation { stop.cancel() }
                val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in manager.getProviders(true) }
                if (provider == null) c.resume(null)
                else manager.getCurrentLocation(provider, stop, app.mainExecutor) { if (c.isActive) c.resume(it) }
            }
        }?.takeIf(::good)
        return found?.let {
            Fix(it.latitude, it.longitude, it.time, it.accuracy, if (it.hasBearing()) it.bearing else null, if (it.hasSpeed()) it.speed else null)
        }
    }

    private fun good(l: Location): Boolean = !l.isMock && l.hasAccuracy() && l.accuracy <= 100 &&
        SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos < 10_000_000_000L

    private fun prefs() = app.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)

    private const val UNDO_SECONDS = 4
    val stateText: Int
        get() = when (state) {
            null -> R.string.rep_checking
            is MapsBridge.State.Ready -> R.string.rep_ready
            MapsBridge.State.NoAnswer -> R.string.rep_no_module
            MapsBridge.State.Refused -> R.string.rep_refused
            MapsBridge.State.NotReady -> R.string.rep_not_ready
        }
}
