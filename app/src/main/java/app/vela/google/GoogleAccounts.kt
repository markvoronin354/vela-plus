package app.vela.google

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.vela.R
import app.vela.core.data.PlaceListStore
import app.vela.core.data.PlaceShortcutStore
import app.vela.core.data.RecentPlace
import app.vela.core.data.RecentPlaceStore
import app.vela.core.data.RecentQuery
import app.vela.core.data.RecentSearchStore
import app.vela.core.google.AccountParsers
import app.vela.core.google.AccountPlace
import app.vela.core.google.AccountRecent
import app.vela.core.google.GoogleAccount
import app.vela.core.google.GoogleAccountStore
import app.vela.core.model.LatLng
import app.vela.core.model.Place
import app.vela.core.model.SavedPlace
import app.vela.core.model.ShortcutKind
import app.vela.ui.GoogleFree
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Where the Google account copy meets the rest of Vela (fork). The account's labels and lists are
 * ordinary Vela lists with ids of their own ([GoogleAccount.mergeInto]), so the map, search and the
 * lists sheet show them without knowing about any of this; edits to them come here instead.
 */
object GoogleAccounts {
    private lateinit var app: Context
    private lateinit var recentPlaces: RecentPlaceStore
    private lateinit var recentSearches: RecentSearchStore
    private val store by lazy { GoogleAccountStore.get(app) }

    val account get() = store.account

    /** Wires the stores together; [changed] is told whenever the lists, shortcuts or recents are new. */
    fun attach(
        context: Context, scope: CoroutineScope, lists: PlaceListStore, shortcuts: PlaceShortcutStore,
        places: RecentPlaceStore, searches: RecentSearchStore, changed: () -> Unit,
    ) {
        app = context.applicationContext
        recentPlaces = places
        recentSearches = searches
        lists.guard = { store.account.value.mergeInto(it, context.getString(R.string.gacct_labels)) }
        scope.launch {
            store.account.map { Triple(it.labels, it.lists, it.syncedAt) }.distinctUntilChanged().collect {
                withContext(Dispatchers.IO) { lists.refresh(); giveShortcuts(shortcuts) }
                changed()
            }
        }
    }

    /** Google's Home and Work fill empty shortcuts, each address once: one cleared here stays cleared. */
    private fun giveShortcuts(shortcuts: PlaceShortcutStore) {
        for (l in store.account.value.labels.filter { it.fixed }) {
            if (store.account.value.shortcutsGiven[l.name] == l.place.key) continue
            val kind = if (l.name == AccountParsers.HOME) ShortcutKind.HOME else ShortcutKind.WORK
            if (shortcuts.get(kind) == null) shortcuts.set(kind, saved(l.place).copy(bare = true, streetKept = true))
            store.edit { it.copy(shortcutsGiven = it.shortcutsGiven + (l.name to l.place.key)) }
        }
    }

    private fun saved(p: AccountPlace) = SavedPlace(GoogleAccount.ENTRY_PREFIX + p.key, p.name, p.lat, p.lng, p.address, featureId = p.id)

    private fun addRecents(got: List<AccountRecent>) {
        recentSearches.merge(got.filter { it.place == null }.map { RecentQuery(it.text, it.at) })
        recentPlaces.merge(got.mapNotNull { r -> r.place?.let { RecentPlace(saved(it), r.at) } })
    }

    suspend fun sync(web: WebView): GoogleSync.Outcome = GoogleSync(web, store, ::addRecents).run()

    fun signOut() = store.edit { GoogleAccount(auto = it.auto) }
    fun setAuto(on: Boolean) = store.edit { it.copy(auto = on) }

    // ---- Labels ----

    private fun keyOf(p: Place) = if (p.featureId == null && p.id.startsWith(GoogleAccount.ENTRY_PREFIX)) p.id.removePrefix(GoogleAccount.ENTRY_PREFIX)
        else AccountPlace.keyOf(p.featureId, p.location.lat, p.location.lng)

    fun labelOf(a: GoogleAccount, p: Place): String? = a.labelOf(keyOf(p))?.name
    fun pendingOf(a: GoogleAccount, p: Place) = a.pending(keyOf(p))

    /** Whether [name] may be used: Home and Work belong to Vela's own shortcuts. */
    fun allowed(name: String): Boolean = name.isNotBlank() && !name.trim().equals(AccountParsers.HOME, true) && !name.trim().equals(AccountParsers.WORK, true)

    fun setLabel(p: Place, name: String) {
        if (!allowed(name)) return
        // A place already labeled keeps its own record: [p] may carry the label as its name.
        val place = account.value.labelOf(keyOf(p))?.place
            ?: AccountPlace(p.featureId?.takeIf { it.startsWith("0x") }, p.name, p.location.lat, p.location.lng, p.address)
        store.edit { it.setLabel(place, name, System.currentTimeMillis()) }
    }

    fun removeLabel(p: Place) = removeLabels(setOf(GoogleAccount.ENTRY_PREFIX + keyOf(p)))
    private fun removeLabels(entryIds: Set<String>) = store.edit { a ->
        entryIds.fold(a) { all, id -> all.removeLabel(id.removePrefix(GoogleAccount.ENTRY_PREFIX), System.currentTimeMillis()) }
    }

    fun retry(p: Place) = store.edit { a -> a.pending(keyOf(p))?.let(a::retry) ?: a }
    fun undo(p: Place) = store.edit { a -> a.pending(keyOf(p))?.let(a::discard) ?: a }

    // ---- Edits made through Vela's list screens ----

    /** The place to open for a label's row or pin: under its own name, so the label is never part
     *  of a lookup. Null for anything else. */
    fun opened(p: Place): Place? = account.value.labeledPlace(p.id, p.name)?.takeIf { it.name != p.name }
        ?.let { Place(id = p.id, name = it.name, location = LatLng(it.lat, it.lng), address = it.address, featureId = it.id) }

    /** A rename of a label's row goes to Google. True when it was one. */
    fun renamed(p: Place, name: String): Boolean {
        if (account.value.labeledPlace(p.id, p.name) == null) return false
        if (allowed(name)) setLabel(p, name) else say(R.string.gacct_home_work)
        return true
    }

    /** Places taken out of [listId]. True when it is an account list, which this then handles. */
    fun removedFrom(listId: String, entryIds: Set<String>): Boolean {
        if (!GoogleAccount.isAccountList(listId)) return false
        if (listId == GoogleAccount.LABELS_ID) removeLabels(entryIds) else say(R.string.gacct_read_only)
        return true
    }

    /** Whether [listId] is an account list, which cannot be changed this way; says so. */
    fun blocks(listId: String): Boolean = GoogleAccount.isAccountList(listId).also { if (it) say(R.string.gacct_read_only) }

    private fun say(text: Int) = Toast.makeText(app, app.getString(text), Toast.LENGTH_LONG).show()

    // ---- The signed-in page, while the map is open ----

    /** Sends label edits as they are made and refreshes the copy now and then, never during a drive. */
    fun host(activity: ComponentActivity, navigating: Flow<Boolean>) {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                coroutineScope {
                    launch { sendLabels(activity, navigating) }
                    launch { refresh(activity, navigating) }
                }
            }
        }
    }

    private suspend fun refresh(activity: ComponentActivity, navigating: Flow<Boolean>) {
        delay(8_000) // the map loads first
        val a = account.value
        val last = a.syncedAt ?: return
        if (!a.auto || System.currentTimeMillis() - last < SYNC_EVERY_MS || navigating.first() || !usable()) return
        withPage(activity) { sync(it) }
    }

    private suspend fun sendLabels(activity: ComponentActivity, navigating: Flow<Boolean>) {
        var wait = 0L
        while (true) {
            account.first { it.nextChange() != null }
            navigating.first { !it }
            val ok = if (usable()) withPage(activity) { GoogleLabels(it, store).sendAll() }
            else { GoogleLabels.status.value = app.getString(R.string.gacct_sign_in_again); false }
            wait = if (ok) 0 else (wait * 2).coerceIn(20_000, 300_000)
            delay(wait)
        }
    }

    private fun usable() = !GoogleFree.on.value && GoogleWeb.supported() && GoogleWeb.signedIn()

    /** Lends [use] the signed-in page. It only works fully while it is really drawn, so it sits full
     *  size underneath the app. */
    private suspend fun <T> withPage(activity: ComponentActivity, use: suspend (WebView) -> T): T = GoogleWeb.busy.withLock {
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val web = GoogleWeb.create(activity)
        web.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        web.isFocusable = false // never take the keyboard from the search box
        root.addView(web, 0, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        try { use(web) } finally { root.removeView(web); web.destroy() }
    }

    private const val SYNC_EVERY_MS = 6 * 3600_000L
}
