package app.vela.core.google

import app.vela.core.model.ListPlace
import app.vela.core.model.PlaceList
import kotlinx.serialization.Serializable
import java.util.Locale

/** A place copied from the Google account. [id] is Google's feature id, missing for a bare point. */
@Serializable
data class AccountPlace(
    val id: String?,
    val name: String,
    val lat: Double,
    val lng: Double,
    val address: String? = null,
    val note: String = "",
) {
    /** What tells places apart: Google's id, or the position for one without it. */
    val key: String get() = keyOf(id, lat, lng)

    companion object {
        fun keyOf(id: String?, lat: Double, lng: Double): String =
            id?.takeIf { it.startsWith("0x") } ?: String.format(Locale.US, "%.5f,%.5f", lat, lng)
    }
}

/** A label on a place. [fixed] marks the account's own Home and Work, which are not edited here. */
@Serializable
data class AccountLabel(val name: String, val place: AccountPlace, val fixed: Boolean = false)

@Serializable
data class AccountList(val id: String, val name: String, val icon: String? = null, val places: List<AccountPlace> = emptyList())

/** Something searched for or opened on Google Maps. [place] is null for a plain search. */
data class AccountRecent(val text: String, val place: AccountPlace?, val at: Long)

/** What identifies a Google list before its places are read. */
data class ListHeader(val id: String, val type: Int, val flags: List<Int>, val name: String, val icon: String?, val count: Int?)

/** A label edit on its way to Google. [from] is null when adding, [to] is null when removing. */
@Serializable
data class LabelChange(
    val place: AccountPlace,
    val from: String?,
    val to: String?,
    val at: Long,
    val doneAt: Long? = null,
    val error: String? = null,
)

/** One sync's worth of account data; null marks a part that could not be read. */
data class AccountCopy(val lists: List<AccountList>?, val labels: List<AccountLabel>?, val recents: List<AccountRecent>?)

/**
 * The copy of the signed-in Google account kept on the device, and the label edits on their way
 * back to it. Changes return a new copy.
 */
@Serializable
data class GoogleAccount(
    val labels: List<AccountLabel> = emptyList(),
    val lists: List<AccountList> = emptyList(),
    /** When the account was last copied (epoch ms); null when it is not synced at all. */
    val syncedAt: Long? = null,
    /** Label edits waiting to reach Google, and ones it accepted recently. */
    val changes: List<LabelChange> = emptyList(),
    /** Google history up to this time was handed to the recents already. Each entry goes over once,
     *  so one removed here does not come back with the next sync. */
    val historyAt: Long = 0,
    /** The Google Home and Work handed to the shortcuts already, by place key. */
    val shortcutsGiven: Map<String, String> = emptyMap(),
    /** Refresh the copy by itself now and then while the app is open. */
    val auto: Boolean = true,
) {
    val signedIn: Boolean get() = syncedAt != null

    /** The label Google keeps for a place; it allows one each besides Home and Work. */
    fun labelOf(key: String): AccountLabel? = labels.firstOrNull { !it.fixed && it.place.key == key }

    fun setLabel(place: AccountPlace, name: String, now: Long): GoogleAccount {
        val to = name.trim()
        val from = labelOf(place.key)?.name
        if (!signedIn || to.isEmpty() || to == from) return this
        return change(LabelChange(place, from, to, now))
    }

    fun removeLabel(key: String, now: Long): GoogleAccount {
        val l = labelOf(key) ?: return this
        return if (signedIn) change(LabelChange(l.place, l.name, null, now)) else this
    }

    private fun change(c: LabelChange) = copy(labels = labels.with(c), changes = changes + c)

    private fun List<AccountLabel>.with(c: LabelChange): List<AccountLabel> {
        val rest = filterNot { !it.fixed && it.place.key == c.place.key && it.name == c.from }
        return if (c.to == null || rest.any { !it.fixed && it.place.key == c.place.key && it.name == c.to }) rest
        else rest + AccountLabel(c.to, c.place)
    }

    /** The next edit to send. One that Google refused holds back later edits of the same place. */
    fun nextChange(): LabelChange? =
        changes.firstOrNull { c -> c.doneAt == null && changes.none { it.error != null && it.place.key == c.place.key } }

    /** The unsent edit of a place, the refused one first. */
    fun pending(key: String): LabelChange? =
        changes.filter { it.doneAt == null && it.place.key == key }.let { l -> l.firstOrNull { it.error != null } ?: l.firstOrNull() }

    fun sent(c: LabelChange, now: Long) =
        copy(changes = changes.map { if (it == c) it.copy(doneAt = now) else it }.filterNot { it.expired(now) })

    fun refused(c: LabelChange, why: String) = copy(changes = changes.map { if (it == c) it.copy(error = why) else it })

    fun retry(c: LabelChange) = copy(changes = changes.map { if (it == c) it.copy(error = null) else it })

    /** Gives up on [c] and any later edits of its place, going back to the label Google has. */
    fun discard(c: LabelChange): GoogleAccount {
        val undone = changes.filter { it.doneAt == null && it.place.key == c.place.key }
        val first = undone.firstOrNull() ?: return this
        val names = undone.mapNotNull { it.to }
        val rest = labels.filterNot { !it.fixed && it.place.key == c.place.key && it.name in names }
        return copy(
            labels = if (first.from == null) rest else rest + AccountLabel(first.from, c.place),
            changes = changes - undone.toSet(),
        )
    }

    private fun LabelChange.expired(now: Long) = doneAt != null && now - doneAt > SETTLE_MS

    /** Replaces what was copied before. A part that could not be read keeps its earlier copy. */
    fun withCopy(got: AccountCopy, now: Long): GoogleAccount {
        // Google's own list trails behind an edit it just took, so recent ones are applied on top.
        val current = changes.filterNot { it.expired(now) }
        return copy(
            labels = got.labels?.let { g -> current.fold(g) { all, c -> all.with(c) } } ?: labels,
            lists = got.lists ?: lists,
            changes = current,
            historyAt = maxOf(historyAt, got.recents?.maxOfOrNull { it.at } ?: 0),
            syncedAt = now,
        )
    }

    /** The history in [got] that was not handed over by an earlier sync. */
    fun newRecents(got: AccountCopy): List<AccountRecent> = got.recents.orEmpty().filter { it.at > historyAt }

    /** The account as Vela lists: the labels first, then its lists. */
    fun toPlaceLists(labelsName: String): List<PlaceList> {
        if (!signedIn) return emptyList()
        val named = labels.filterNot { it.fixed }.sortedBy { it.name.lowercase() }.map { l ->
            entry(l.place).copy(name = l.name, address = listOfNotNull(l.place.name.takeUnless { n -> n == l.name || l.place.address?.startsWith(n) == true }, l.place.address).joinToString(", ").ifBlank { null })
        }.distinctBy { it.id }
        val own = if (named.isEmpty()) emptyList() else listOf(PlaceList(LABELS_ID, labelsName, icon = "flag", color = LABELS_COLOR, places = named))
        return own + lists.map { l ->
            PlaceList(LIST_PREFIX + l.id, l.name, icon = l.icon?.let { "emoji:$it" } ?: "bookmark", places = l.places.map(::entry).distinctBy { it.id })
        }
    }

    private fun entry(p: AccountPlace) =
        ListPlace(ENTRY_PREFIX + p.key, p.name, p.lat, p.lng, p.address, p.note.ifBlank { null }, p.id)

    /** The place under a label's entry, by the entry's id and the label shown for it. */
    fun labeledPlace(entryId: String, shownName: String): AccountPlace? {
        if (!entryId.startsWith(ENTRY_PREFIX)) return null
        return labelOf(entryId.removePrefix(ENTRY_PREFIX))?.takeIf { it.name == shownName }?.place
    }

    /**
     * [all] with the account's lists as the account has them. They are read-only copies, so an edit
     * to their places does not hold; how a list looks and where it stands is the user's own, and
     * stays. A list the account no longer has goes, and a new one joins at the end (the labels go
     * first).
     */
    fun mergeInto(all: List<PlaceList>, labelsName: String): List<PlaceList> {
        val fresh = toPlaceLists(labelsName).associateByTo(LinkedHashMap()) { it.id }
        val kept = all.mapNotNull { old ->
            if (!isAccountList(old.id)) return@mapNotNull old
            val new = fresh.remove(old.id) ?: return@mapNotNull null
            val icons = old.places.mapNotNull { p -> p.icon?.let { p.id to it } }.toMap()
            old.copy(name = new.name, shapes = emptyList(), places = if (icons.isEmpty()) new.places else new.places.map { it.copy(icon = icons[it.id]) })
        }
        val (labels, lists) = fresh.values.partition { it.id == LABELS_ID }
        return labels + kept + lists
    }

    companion object {
        /** How long Google's label list may take to show a change. */
        const val SETTLE_MS = 10 * 60_000L
        const val LIST_PREFIX = "google:"
        const val LABELS_ID = "google:labels"
        const val ENTRY_PREFIX = "gacct:"
        private const val LABELS_COLOR = 0xFF1A73E8

        fun isAccountList(id: String): Boolean = id.startsWith(LIST_PREFIX)
    }
}
