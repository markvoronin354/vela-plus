package app.vela.reports

import android.app.BroadcastOptions
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Talks to the "Maps Adblock" module inside Google Maps, which sends reports through Maps' own sender and
 * account. Vela never talks to Google's report service itself.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal class MapsBridge(private val app: Context) {
    sealed interface State {
        data class Ready(val types: List<String>) : State
        data object NoAnswer : State
        /** The module is there but does not know this app's signature. */
        data object Refused : State
        data object NotReady : State
    }

    private var bound: ServiceConnection? = null

    /** Starts Maps' process, not its screen, by binding a service it exports; the action means nothing to it. */
    fun wake() {
        if (bound != null) return
        val c = object : ServiceConnection {
            override fun onServiceConnected(n: ComponentName, b: IBinder?) = Unit
            override fun onServiceDisconnected(n: ComponentName) = Unit
        }
        val ok = runCatching { app.bindService(Intent(ACTION).setClassName(MAPS, SERVICE), c, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        if (ok) bound = c else runCatching { app.unbindService(c) } // released even when binding failed
    }

    fun release() {
        bound?.let { runCatching { app.unbindService(it) } }
        bound = null
    }

    /** Wakes Maps and waits until it could send a report. */
    suspend fun ready(): State {
        wake()
        val until = SystemClock.elapsedRealtime() + READY_WAIT_MS
        var last: State = State.NoAnswer
        while (SystemClock.elapsedRealtime() < until) {
            val (code, out) = ask(Bundle().apply { putString("op", "ready") }, 3_000)
            when {
                code == REFUSED -> return State.Refused
                code == ANSWERED && out?.getBoolean("ready") == true -> return State.Ready(out.getStringArrayList("types").orEmpty())
                code == ANSWERED -> last = State.NotReady
            }
            delay(400)
        }
        return last
    }

    /** Sent once and never repeated: a repeat could make a second report. */
    suspend fun send(r: ReportRequest): ReportResult {
        val (code, out) = ask(
            Bundle().apply {
                putString("op", "send")
                putString("type", r.type)
                putDouble("lat", r.fix.lat)
                putDouble("lng", r.fix.lng)
                putLong("time", r.fix.time)
                putFloat("accuracy", r.fix.accuracy)
                r.fix.bearing?.let { putFloat("bearing", it) }
                r.fix.speed?.let { putFloat("speed", it) }
                putBoolean("real", r.real)
            },
            15_000,
        )
        return if (code == REFUSED) ReportResult.FAILED else ReportResult.of(out?.getString("status"))
    }

    private suspend fun ask(extras: Bundle, waitMs: Long): Pair<Int, Bundle?> {
        val answer = CompletableDeferred<Pair<Int, Bundle?>>()
        val intent = Intent(ACTION).setPackage(MAPS).addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtras(extras)
        // Sharing the identity lets the module check who is asking.
        val options = BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle()
        app.sendOrderedBroadcast(
            intent, null, options,
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) { answer.complete(resultCode to getResultExtras(false)) }
            },
            Handler(Looper.getMainLooper()), 0, null, null,
        )
        return withTimeoutOrNull(waitMs) { answer.await() } ?: (0 to null)
    }

    companion object {
        const val MAPS = "com.google.android.apps.maps"
        private const val ACTION = "dev.stormovar.gmapsadblock.REPORT"
        private const val SERVICE = "com.google.android.apps.gmm.wearable.GmmWearableListenerService"
        private const val ANSWERED = 1
        private const val REFUSED = 2
        private const val READY_WAIT_MS = 15_000L

        fun supported(context: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            runCatching { context.packageManager.getApplicationInfo(MAPS, 0).enabled }.getOrDefault(false)
    }
}
