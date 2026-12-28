package app.vela.google

import android.webkit.WebView
import app.vela.core.google.AccountPlace
import app.vela.core.google.GoogleAccountStore
import app.vela.core.google.LabelChange
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

/**
 * Sends label changes made here to the signed-in Google account.
 *
 * Each change opens the place on Google's own page in [web] and uses its label box. What the page shows is compared with what
 * the change expects before anything is touched, and read back afterwards, so repeating an interrupted change is harmless.
 */
class GoogleLabels(private val web: WebView, private val store: GoogleAccountStore) {
    private class Later(message: String, val unconfirmed: Boolean = false) : Exception(message)
    private class Refused(message: String) : Exception(message)
    private data class Page(val ready: Boolean, val account: Boolean, val label: String?)

    /** Sends everything waiting. False if something should be tried again later. */
    suspend fun sendAll(): Boolean {
        GoogleWeb.desktop(web)
        while (true) {
            val change = store.account.value.nextChange() ?: return true
            status.value = null
            try {
                send(change)
                tries.remove(change.at)
                store.edit { it.sent(change, System.currentTimeMillis()) }
            } catch (e: Refused) {
                store.edit { it.refused(change, e.message!!) }
            } catch (e: Later) {
                val n = if (e.unconfirmed) tries.merge(change.at, 1, Int::plus)!! else 0
                if (n < MAX_TRIES) { status.value = e.message; return false }
                tries.remove(change.at)
                store.edit { it.refused(change, e.message!!) }
            }
        }
    }

    private suspend fun send(c: LabelChange) {
        var page = open(c.place)
        if (same(page.label, c.to)) return
        if (!same(page.label, c.from)) {
            // The page can trail behind a change made moments ago, so look twice before giving up.
            delay(5000)
            page = open(c.place)
            if (same(page.label, c.to)) return
            if (!same(page.label, c.from)) throw Refused(page.label?.let { "Google has “$it” on this place" } ?: "Google no longer has this label")
        }
        run(OPEN_BOX)
        if (waitFor(6000) { bool(run(BOX_OPEN)) } == null) throw Later("Google's label box didn't open", true)
        val done = run(if (c.to == null) remove(c.from.orEmpty()) else type(c.from.orEmpty(), c.to.orEmpty()))
        if (!bool(done)) throw Later("Google's label box didn't accept the change", true)
        if (c.to != null) { delay(700); run(ENTER) }
        waitFor(10_000) { same(read().label, c.to) } ?: throw Later("Google didn't confirm the change", true)
        // The page updates itself before Google answers, so ask Google afresh.
        delay(2000)
        if (!same(open(c.place).label, c.to)) throw Later("Google didn't confirm the change", true)
    }

    /** Loads the place and waits until its label control and the account are both there. */
    private suspend fun open(p: AccountPlace): Page {
        run("window.velaOld=true")
        val where = p.id?.takeIf { it.startsWith("0x") }?.let { "/data=!4m2!3m1!1s$it" } ?: String.format(Locale.US, "%.6f,%.6f", p.lat, p.lng)
        web.loadUrl("${GoogleWeb.MAPS}/place/$where?hl=en")
        var last = Page(ready = false, account = false, label = null)
        waitFor(30_000) { last = read(); last.ready && last.account } ?: throw when {
            last.account -> Refused("Google doesn't offer labels for this place")
            last.ready -> Later("Sign in to Google again to save this")
            else -> Later("Couldn't reach Google. Trying again soon.")
        }
        delay(500)
        return read()
    }

    private suspend fun read(): Page {
        val o = run(READ) as? JsonObject
        fun flag(k: String) = (o?.get(k) as? JsonPrimitive)?.booleanOrNull == true
        return Page(flag("ready"), flag("account"), (o?.get("label") as? JsonPrimitive)?.contentOrNull)
    }

    private suspend fun waitFor(ms: Long, test: suspend () -> Boolean): Unit? = withTimeoutOrNull(ms) { while (!test()) delay(400) }
    private fun bool(e: Any?) = (e as? JsonPrimitive)?.booleanOrNull == true

    private suspend fun run(code: String): Any? {
        val answer = CompletableDeferred<String?>()
        web.evaluateJavascript(code) { answer.complete(it) }
        return withTimeoutOrNull(5000) { answer.await() }?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() }
    }

    companion object {
        /** Why waiting changes haven't been sent yet, if something is in the way. */
        val status = MutableStateFlow<String?>(null)
        private const val MAX_TRIES = 3
        private val tries = HashMap<Long, Int>()

        /** Pages collapse spaces when they show a label. */
        internal fun same(a: String?, b: String?) = tidy(a) == tidy(b)
        private fun tidy(s: String?) = s?.trim()?.replace(Regex("\\s+"), " ")?.takeIf { it.isNotEmpty() }

        private const val INPUT = "document.querySelector('input[jsaction*=\"aliasEditor.select\"]')"
        private const val BOX_OPEN = "!!$INPUT"
        // Icons in the text are private-use characters.
        private const val READ = """(()=>{
            if(window.velaOld)return {};
            const all=[...document.querySelectorAll('[jsaction*="editAliasNickname"]')];
            const lines=all.map(e=>(e.innerText||'').replace(/[\uE000-\uF8FF]/g,'').split('\n').map(s=>s.trim()).filter(Boolean));
            const named=lines.find(l=>l[0]==='Label'&&l.length>1), empty=lines.some(l=>l[0]==='Add a label');
            return {ready:!!named||empty,account:!!document.querySelector('a[aria-label*="Google Account"]'),label:named?named.slice(1).join(' '):null}
        })()"""
        private const val OPEN_BOX = """(()=>{
            const all=[...document.querySelectorAll('[jsaction*="editAliasNickname"]')];
            const e=all.find(x=>/Edit your label/.test(x.ariaLabel||''))||all[0];if(e)e.click()
        })()"""
        private const val SAME = "const tidy=s=>s.trim().replace(/\\s+/g,' ');"
        private fun type(from: String, to: String) = """(()=>{$SAME
            const i=$INPUT;if(!i||tidy(i.value)!==tidy(${JsonPrimitive(from)}))return false;
            i.focus();i.select();document.execCommand('insertText',false,${JsonPrimitive(to)});return i.value===${JsonPrimitive(to)}
        })()"""
        private const val ENTER = """(()=>{const i=$INPUT;if(!i)return;
            for(const t of ['keydown','keypress','keyup'])i.dispatchEvent(new KeyboardEvent(t,{key:'Enter',code:'Enter',keyCode:13,which:13,charCode:t==='keypress'?13:0,bubbles:true,cancelable:true}))
        })()"""
        private fun remove(from: String) = """(()=>{$SAME
            const i=$INPUT,b=document.querySelector('button[jsaction*="aliasEditor.remove"]');
            if(!i||!b||tidy(i.value)!==tidy(${JsonPrimitive(from)}))return false;b.click();return true
        })()"""
    }
}
