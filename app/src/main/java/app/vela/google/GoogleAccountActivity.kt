package app.vela.google

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import app.vela.R
import app.vela.ui.AppLocale
import app.vela.ui.theme.VelaTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/** Signing in to Google on Google's own page, and syncing on request (fork). */
class GoogleAccountActivity : ComponentActivity() {
    private enum class Step { SIGN_IN, WORKING, DONE }

    private var step by mutableStateOf(Step.SIGN_IN)
    private var message by mutableStateOf("")
    private var web by mutableStateOf<WebView?>(null)
    private var sync: Job? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLocale.wrap(newBase, app.vela.ui.AdaptiveDensity.override(newBase)))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { VelaTheme { Content() } }
        when {
            !GoogleWeb.supported() -> { step = Step.DONE; message = getString(R.string.gacct_webview_old) }
            GoogleWeb.signedIn() -> startSync()
            else -> signIn()
        }
    }

    override fun onDestroy() { web?.destroy(); super.onDestroy() }

    @Composable
    private fun Content() = Surface(Modifier.fillMaxSize()) {
        val working by GoogleSync.status.collectAsState()
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (step) {
                        Step.SIGN_IN -> stringResource(R.string.gacct_sign_in_hint)
                        Step.WORKING -> working ?: stringResource(R.string.gacct_syncing)
                        Step.DONE -> message
                    }, Modifier.weight(1f),
                )
                TextButton(::finish) { Text(stringResource(if (step == Step.DONE) R.string.gacct_done else R.string.gacct_close)) }
            }
            if (step == Step.WORKING) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (step == Step.DONE && GoogleWeb.supported()) TextButton({ if (GoogleWeb.signedIn()) startSync() else signIn() }, Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(R.string.gacct_sync_now))
            }
            web?.let { w -> key(w) { AndroidView({ w }, Modifier.fillMaxWidth().weight(1f)) } }
        }
    }

    /** Each run gets a fresh page, so answers from an earlier one cannot be mixed in. */
    private fun freshWeb() = GoogleWeb.create(this) { url ->
        val u = Uri.parse(url)
        if (step == Step.SIGN_IN && u.host == "www.google.com" && u.path.orEmpty().startsWith("/maps") && GoogleWeb.signedIn()) startSync()
    }.also { val old = web; web = it; old?.post { old.destroy() } }

    private fun signIn() {
        step = Step.SIGN_IN
        freshWeb().loadUrl("https://accounts.google.com/ServiceLogin?hl=en&continue=" + Uri.encode(GoogleWeb.MAPS))
    }

    private fun startSync() {
        sync?.cancel()
        step = Step.WORKING
        val w = freshWeb()
        sync = lifecycleScope.launch { message = GoogleWeb.busy.withLock { GoogleAccounts.sync(w) }.text; step = Step.DONE }
    }
}
