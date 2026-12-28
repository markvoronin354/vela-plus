package app.vela.google

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Log
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import app.vela.core.google.AccountCopy
import app.vela.core.google.AccountLabel
import app.vela.core.google.AccountList
import app.vela.core.google.AccountParsers
import app.vela.core.google.AccountPlace
import app.vela.core.google.AccountRecent
import app.vela.core.google.GoogleAccountStore
import app.vela.core.google.ListHeader
import app.vela.core.google.UnexpectedAnswer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Copies labels, lists and recent history from the signed-in Google account (fork).
 *
 * Google only answers these requests when its own Maps page makes them, so this drives that page in [web] the way a person
 * would (open Saved, open Labeled, scroll) and reads the answers. The session never leaves the WebView: search, routes and
 * navigation do not use it.
 */
class GoogleSync(private val web: WebView, private val store: GoogleAccountStore, private val onRecents: (List<AccountRecent>) -> Unit) {
    data class Outcome(val ok: Boolean, val text: String)

    private val pages = Channel<JsonElement>(Channel.UNLIMITED)
    private val recents = CompletableDeferred<List<AccountRecent>>()
    private val answers = HashMap<String, CompletableDeferred<String?>>()

    suspend fun run(): Outcome {
        val result = try {
            listen()
            copy()
        } catch (e: UnexpectedAnswer) {
            Log.w("VelaGoogleSync", "answer not understood: ${e.message}")
            Outcome(false, "Google's data has changed, so it couldn't be read. Your existing copy is untouched.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            status.value = null
            throw e
        }
        status.value = if (result.ok) null else "Sync didn't finish. Tap to try again."
        return result
    }

    @SuppressLint("RequiresFeature")
    private fun listen() {
        WebViewCompat.addWebMessageListener(web, "velaAccount", ORIGIN) { _, message, _, _, _ -> message.data?.let(::received) }
        WebViewCompat.addDocumentStartJavaScript(web, WATCH, ORIGIN)
    }

    private fun received(data: String) {
        val o = Json.parseToJsonElement(data) as? JsonObject ?: return
        fun text(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
        val body = text("text")
        when (text("kind")) {
            "saved" -> body?.let { b -> runCatching { AccountParsers.root(b) }.onSuccess { pages.trySend(it) } }
            // An unreadable answer is skipped, since the page may still get a good one.
            "recent" -> body?.let { b ->
                val root = runCatching { AccountParsers.root(b) }.getOrNull()
                val found = runCatching { root?.let(AccountParsers::recents) }.getOrNull()
                if (found != null) recents.complete(found) else Log.i("VelaGoogleSync", "Sync: an answer without history, ${b.length} chars")
            }
            "list" -> answers.remove(text("id"))?.complete(body)
        }
    }

    private suspend fun copy(): Outcome {
        status.value = "Opening Google Maps…"
        // The Saved button and its requests exist only on the desktop version of the site.
        GoogleWeb.desktop(web)
        var first: JsonElement? = null
        var labels: List<AccountLabel>? = null
        // Now and then the page gets its data but never draws the panel, and only opening it afresh helps.
        for (attempt in 1..3) {
            if (attempt > 1) Log.i("VelaGoogleSync", "Sync: opening the page again")
            web.loadUrl("${GoogleWeb.MAPS}?hl=en")
            while (pages.tryReceive().isSuccess) Unit // answers to the previous page
            val page = withTimeoutOrNull(30_000) {
                var p: JsonElement? = null
                while (p == null) { js(PRESS_SAVED); p = nextPage(3000) }
                p
            } ?: continue
            if (!AccountParsers.looksLikeLists(page)) throw UnexpectedAnswer("No lists block")
            first = page
            // Labels before lists: leaving the Labeled tab would stop its scrolling.
            labels = copyLabels(page)
            if (labels != null) break
        }
        if (first == null) return Outcome(false, "Google Maps didn't show your saved places. If the page below asks for something, finish it and try again.")
        val lists = copyLists(AccountParsers.listHeaders(first))
        val history = withTimeoutOrNull(3000) { recents.await() } ?: run {
            // The page doesn't ask for history every time it opens, so give it another go.
            status.value = "Copying history…"
            Log.i("VelaGoogleSync", "Sync: asking for history again")
            web.reload()
            withTimeoutOrNull(20_000) { recents.await() }
        }
        if (labels == null && lists == null && history == null) return Outcome(false, "Nothing could be read. Your existing copy is untouched.")
        val got = AccountCopy(lists, labels, history)
        onRecents(store.account.value.newRecents(got))
        store.edit { it.withCopy(got, System.currentTimeMillis()) }

        val parts = listOfNotNull(labels?.let { "${it.size} labels" }, lists?.let { l -> "${l.sumOf { it.places.size }} places in ${l.size} lists" }, history?.let { "${it.size} recent searches and places" })
        val missed = listOfNotNull("labels".takeIf { labels == null }, "lists".takeIf { lists == null }, "history".takeIf { history == null })
        return Outcome(missed.isEmpty(), "Copied ${parts.joinToString()}." + if (missed.isEmpty()) "" else " Couldn't read your ${missed.joinToString(" or ")}, so the earlier copy was kept.")
    }

    /** All labels, or null if any page is missing: a partial set would look like labels had been deleted. */
    private suspend fun copyLabels(first: JsonElement): List<AccountLabel>? {
        // An account without labels simply has no such block.
        var page = AccountParsers.labels(first) ?: return emptyList()
        val all = LinkedHashSet(page.labels)
        repeat(MAX_PAGES) {
            if (page.next == null) { Log.i("VelaGoogleSync", "Sync: Google lists ${all.size} labels"); return all.toList() }
            status.value = "Copying labels (${all.size} so far)…"
            page = withTimeoutOrNull(12_000) {
                var next: AccountParsers.LabelPage? = null
                while (next == null) {
                    js(SCROLL_LABELS)
                    // Opening the tab repeats the first page, which has nothing new in it.
                    next = nextPage(2500)?.let(AccountParsers::labels)?.takeIf { p -> p.labels.any { it !in all } || p.next == null }
                }
                next
            } ?: run { Log.w("VelaGoogleSync", "Sync: labels stopped after ${all.size}"); return null }
            all += page.labels
        }
        return null
    }

    private suspend fun copyLists(headers: List<ListHeader>): List<AccountList>? = headers.map { h ->
        status.value = "Copying “${h.name}”…"
        val places = fetchList(h) ?: return null
        delay(300)
        AccountList(h.id, h.name, h.icon, places)
    }

    private suspend fun fetchList(h: ListHeader): List<AccountPlace>? {
        val answer = CompletableDeferred<String?>().also { answers[h.id] = it }
        val url = "/maps/preview/entitylist/getlist?authuser=0&hl=en&gl=us&pb=" + Uri.encode(AccountParsers.listRequest(h))
        js("fetch(${JsonPrimitive(url)}).then(r=>r.ok?r.text():null).catch(()=>null).then(t=>velaAccount.postMessage(JSON.stringify({kind:'list',id:${JsonPrimitive(h.id)},text:t})))")
        val text = withTimeoutOrNull(30_000) { answer.await() } ?: return null
        return withContext(Dispatchers.Default) {
            val places = AccountParsers.listPlaces(AccountParsers.root(text))
            if (places.isEmpty() && (h.count ?: 0) > 0) null else places
        }
    }

    /** Polls, because a receive that times out can drop an answer arriving at that moment. */
    private suspend fun nextPage(ms: Long): JsonElement? {
        repeat((ms / 100).toInt()) { pages.tryReceive().getOrNull()?.let { return it }; delay(100) }
        return null
    }

    private fun js(code: String) = web.evaluateJavascript(code, null)

    companion object {
        /** What a running sync is doing, or that the last one failed. */
        val status = MutableStateFlow<String?>(null)
        private const val MAX_PAGES = 100
        private val ORIGIN = setOf("https://www.google.com")

        private const val PRESS_SAVED = "(()=>{const b=document.querySelector('button[jsaction*=\"navigationrail.saved\"]');if(b)b.click()})()"
        private const val SCROLL_LABELS = """(()=>{
            const t=[...document.querySelectorAll('[role=tab]')].find(b=>/Label+ed/.test(b.innerText||''));
            if(t&&t.ariaSelected!=='true'){t.click();return}
            const e=[...document.querySelectorAll('[role=main],[role=main] *')].filter(e=>e.scrollHeight>e.clientHeight+50&&/auto|scroll/.test(getComputedStyle(e).overflowY)).sort((a,b)=>b.scrollHeight-a.scrollHeight)[0];
            if(e){e.scrollTop=0;requestAnimationFrame(()=>{e.scrollTop=e.scrollHeight})}
        })()"""
        /** Passes on the page's own answers: saved places, and the request for recent history (type 1). */
        private const val WATCH = """(()=>{
            if(window.top!==window)return;
            const kind=u=>{u=String(u&&u.url||u);return u.includes('/locationhistory/preview/mas')?'saved':u.includes('/maps/preview/passiveassist')&&/(!|%21)44e1(!|%21|&|$)/.test(u)?'recent':null};
            const send=(k,t)=>velaAccount.postMessage(JSON.stringify({kind:k,text:t}));
            const open=XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open=function(m,u){const k=kind(u);
                if(k)this.addEventListener('load',()=>{if(this.status!==200)return;const r=this.response;
                    send(k,typeof r==='string'?r:r instanceof ArrayBuffer?new TextDecoder().decode(r):JSON.stringify(r))});
                return open.apply(this,arguments)};
            const get=window.fetch;
            window.fetch=function(u){const p=get.apply(this,arguments),k=kind(u);if(k)p.then(r=>{if(r.ok)r.clone().text().then(t=>send(k,t))}).catch(()=>{});return p};
        })()"""
    }
}
