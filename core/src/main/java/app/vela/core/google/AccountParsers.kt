package app.vela.core.google

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Google answered with something this app does not read. */
class UnexpectedAnswer(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Reads the signed-in Maps page's own answers: untyped nested arrays, every index of which is here. */
object AccountParsers {
    /** Walks nested arrays, giving null rather than throwing when the layout differs. */
    private fun JsonElement?.at(vararg path: Int): JsonElement? {
        var e = this
        for (i in path) e = (e as? JsonArray)?.getOrNull(i) ?: return null
        return e.takeUnless { it is JsonNull }
    }
    private fun JsonElement?.items(vararg path: Int): List<JsonElement> = (at(*path) as? JsonArray).orEmpty()
    private fun JsonElement?.str(vararg path: Int): String? =
        (at(*path) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.ifBlank { null }
    private fun JsonElement?.num(vararg path: Int): Double? = (at(*path) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
    private fun JsonElement?.int(vararg path: Int): Int? = (at(*path) as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    /** Latitude and longitude of the point at [i]. */
    private fun JsonElement?.point(i: Int): Pair<Double, Double>? = (num(i, 2) ?: return null) to (num(i, 3) ?: return null)

    fun root(body: String): JsonElement {
        // Answers start with a ")]}'" line that stops them being run as a script.
        val json = if (body.startsWith(")]}'")) body.substringAfter('\n') else body
        return try {
            Json.parseToJsonElement(json) as? JsonArray
        } catch (e: Exception) {
            throw UnexpectedAnswer("not map data", e)
        } ?: throw UnexpectedAnswer("not map data")
    }

    /** The account's own lists, then the ones it follows. Lists without an id are empty built-in ones. */
    fun listHeaders(root: JsonElement): List<ListHeader> = (root.items(29, 3) + root.items(30, 3)).mapNotNull { l ->
        ListHeader(
            l.str(0, 0) ?: return@mapNotNull null, l.int(0, 1) ?: return@mapNotNull null,
            l.items(0, 2).mapNotNull { it.int(0) }, l.str(4) ?: "List", l.str(17), l.int(12),
        )
    }.distinctBy { it.id }

    /** Whether [listHeaders] can be trusted to be complete, rather than empty because the layout changed. */
    fun looksLikeLists(root: JsonElement): Boolean = root.at(29) is JsonArray

    /** The request for one list's places. Google names a list by its id, type and flags together. */
    fun listRequest(l: ListHeader): String =
        "!1m${2 + 2 * l.flags.size}!1s${l.id}!2e${l.type}" + l.flags.joinToString("") { "!3m1!1e$it" } + "!2e2!3e2!4i500!16b1"

    fun listPlaces(root: JsonElement): List<AccountPlace> = root.items(0, 8).mapNotNull { p ->
        val address = p.str(1, 4) ?: p.str(1, 2)
        val hi = p.str(1, 6, 0)?.toLongOrNull()
        val lo = p.str(1, 6, 1)?.toLongOrNull()
        val at = p.at(1).point(5) ?: return@mapNotNull null
        AccountPlace(
            id = if (hi != null && lo != null) "0x${hi.toULong().toString(16)}:0x${lo.toULong().toString(16)}" else null,
            name = p.str(2) ?: address ?: "Saved place", lat = at.first, lng = at.second,
            address = address, note = p.str(3).orEmpty(),
        )
    }

    /** One page of labeled places. Home and Work come with every page; [next] is set while there are more. */
    data class LabelPage(val labels: List<AccountLabel>, val next: String?)

    fun labels(root: JsonElement): LabelPage? {
        val block = root.at(19) as? JsonArray ?: return null
        val all = listOf(block.at(0), block.at(1)) + block.items(2)
        return LabelPage(all.mapNotNull { l ->
            val at = l.point(0) ?: return@mapNotNull null
            val kind = l.int(5, 0, 0, 0)
            val name = when (kind) { 0 -> HOME; 1 -> WORK; else -> l.str(5, 0, 1) ?: l.str(2) ?: return@mapNotNull null }
            AccountLabel(name, AccountPlace(l.str(14, 0)?.takeIf { it.startsWith("0x") }, l.str(2) ?: name, at.first, at.second, l.str(3)), fixed = kind == 0 || kind == 1)
        }, block.str(3))
    }

    /** Google writes a message as an array, with sparse or high fields in an object at its end, keyed by number. */
    private fun field(message: JsonElement?, n: Int): JsonElement? = (message as? JsonArray)?.let { m ->
        (m.lastOrNull() as? JsonObject)?.get(n.toString()) ?: m.getOrNull(n - 1)
    }?.takeUnless { it is JsonNull }

    /** The account's latest searches and places, or null when the answer holds no history block. */
    fun recents(root: JsonElement): List<AccountRecent>? {
        val block = field(root, 62) ?: return null
        return block.items(2).mapNotNull { r ->
            val at = (r.num(1) ?: return@mapNotNull null).toLong() / 1000
            r.str(4, 0)?.let { return@mapNotNull AccountRecent(it, null, at) }
            val name = r.str(3, 0) ?: return@mapNotNull null
            // Some places come without a position; those are searched for by name when picked.
            AccountRecent(name, r.at(3).point(4)?.let { AccountPlace(r.str(3, 3)?.takeIf { id -> id.startsWith("0x") }, name, it.first, it.second, r.str(3, 2)) }, at)
        }
    }

    const val HOME = "Home"
    const val WORK = "Work"
}
