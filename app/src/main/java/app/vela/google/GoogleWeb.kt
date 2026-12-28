package app.vela.google

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.vela.core.config.CalibrationStore
import kotlinx.coroutines.sync.Mutex

/**
 * The signed-in Google Maps page (fork). It has a WebView profile of its own, so its cookies and
 * storage are apart from Vela's hidden pages: those stay signed out, and starting them on a new
 * Google session does not sign this one out.
 */
object GoogleWeb {
    const val MAPS = "https://www.google.com/maps"
    private const val PROFILE = "google-account"

    /** Held by whoever is using the signed-in page, so a sync and a label change cannot overlap. */
    val busy = Mutex()

    fun supported(): Boolean = listOf(WebViewFeature.MULTI_PROFILE, WebViewFeature.WEB_MESSAGE_LISTENER, WebViewFeature.DOCUMENT_START_SCRIPT)
        .all { WebViewFeature.isFeatureSupported(it) }

    @SuppressLint("RequiresFeature")
    private fun profile(): Profile = ProfileStore.getInstance().getOrCreateProfile(PROFILE)

    /** Main thread, and only when [supported]. */
    fun signedIn(): Boolean = profile().cookieManager.getCookie(MAPS).orEmpty().contains("SAPISID=")

    @SuppressLint("RequiresFeature")
    fun signOut(then: () -> Unit) {
        val p = profile()
        p.webStorage.deleteAllData()
        p.cookieManager.removeAllCookies { p.cookieManager.flush(); then() }
    }

    /** The desktop site: the Saved panel and the label box this app works with exist only there. */
    fun desktop(web: WebView) { web.settings.userAgentString = CalibrationStore.latest.userAgent }

    @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
    fun create(context: Context, onPage: (String) -> Unit = {}): WebView = WebView(context).apply {
        WebViewCompat.setProfile(this, PROFILE) // before anything else touches the view
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setGeolocationEnabled(false)
        webViewClient = object : WebViewClient() {
            // Google's pages offer to open its app; stay here instead.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https"
            override fun onPageFinished(view: WebView, url: String) = onPage(url)
        }
    }
}
