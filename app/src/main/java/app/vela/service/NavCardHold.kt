package app.vela.service

import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Fork: the drive's notification is left as it is while Vela itself is in front ([inFront]), and
 * brought up to date the moment it is not: the shade pulled down, another app, the mini map, the
 * screen off. Each update makes the system redraw whatever shows the notification (a status bar
 * chip, an island), and such a redraw lifts the whole screen to 60 Hz, over the rate a drive asked
 * for ([app.vela.ui.NavRefreshRate]).
 */
object NavCardHold {
    /** Vela's window has the focus, so nothing that shows the notification is being looked at. */
    val inFront = MutableStateFlow(false)

    /** Whether the drive's card is posted now: always when it is new, else on a change while Vela is not [front]. */
    fun posts(new: Boolean, changed: Boolean, front: Boolean): Boolean = new || (changed && !front)

    fun host(activity: ComponentActivity) {
        activity.window.decorView.viewTreeObserver.addOnWindowFocusChangeListener(
            ViewTreeObserver.OnWindowFocusChangeListener { inFront.value = it },
        )
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) { inFront.value = activity.hasWindowFocus() }
            override fun onStop(owner: LifecycleOwner) { inFront.value = false }
        })
    }
}
