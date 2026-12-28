package app.vela.core.google

import app.vela.core.model.PlaceList
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleAccountTest {
    private val cafe = AccountPlace("0x1:0x2", "Cafe", 38.54, -121.74, "1 Main St, Davis", "try the pie")
    private val pin = AccountPlace(null, "Dropped pin", 38.55, -121.75)
    private fun copyOf(vararg names: String) = AccountCopy(null, names.map { AccountLabel(it, cafe) }, null)
    private fun signedIn(vararg names: String) = GoogleAccount().withCopy(copyOf(*names), 1)
    private fun GoogleAccount.names() = labels.map { it.name }

    @Test fun `labels need a sign-in and fixed ones are left alone`() {
        assertEquals(GoogleAccount(), GoogleAccount().setLabel(cafe, "Gym", 5))
        assertEquals(listOf(LabelChange(cafe, null, "Gym", 5)), signedIn().setLabel(cafe, " Gym ", 5).changes)
        val home = GoogleAccount().withCopy(AccountCopy(null, listOf(AccountLabel("Home", cafe, fixed = true)), null), 1)
        assertEquals(home, home.removeLabel(cafe.key, 2))
        assertEquals(listOf("Home", "Mom"), home.setLabel(cafe, "Mom", 2).names())
    }

    @Test fun `label edits go out in order and survive a lagging sync`() {
        var a = signedIn().setLabel(cafe, "A", 2).setLabel(cafe, "B", 3).removeLabel(cafe.key, 4)
        assertEquals(emptyList<String>(), a.names())
        assertEquals(listOf(null to "A", "A" to "B", "B" to null), a.changes.map { it.from to it.to })
        repeat(3) { a = a.sent(a.nextChange()!!, 10) }
        assertNull(a.nextChange())
        for (old in listOf("A", "B")) assertEquals("Google still lists $old", emptyList<String>(), a.withCopy(copyOf(old), 20).names())
        // Later on Google's list is trusted again.
        val later = a.withCopy(copyOf("B"), 11 + GoogleAccount.SETTLE_MS)
        assertEquals(listOf("B"), later.names()); assertEquals(emptyList<LabelChange>(), later.changes)
        // A rename not sent yet shows once, whether or not Google has it already.
        val r = signedIn("A").setLabel(cafe, "B", 2)
        for (g in listOf("A", "B")) assertEquals(listOf("B"), r.withCopy(copyOf(g), 3).names())
    }

    @Test fun `a refused edit can be retried or undone`() {
        var a = signedIn("A").setLabel(cafe, "B", 2).setLabel(cafe, "C", 3).setLabel(pin, "Other", 4)
        a = a.refused(a.nextChange()!!, "no")
        assertEquals("other places carry on", pin, a.nextChange()!!.place)
        val c = a.pending(cafe.key)!!
        assertEquals("no", c.error)
        assertEquals("B", a.retry(c).nextChange()!!.to)
        val undone = a.discard(c)
        assertEquals(setOf("A", "Other"), undone.names().toSet())
        assertEquals(listOf("Other"), undone.changes.map { it.to })
        val removed = signedIn("A").removeLabel(cafe.key, 2)
        assertEquals(listOf("A"), removed.discard(removed.changes.single()).names())
        val added = signedIn().setLabel(cafe, "A", 2)
        assertEquals(emptyList<String>(), added.discard(added.changes.single()).names())
    }

    @Test fun `a part that could not be read keeps its copy`() {
        val a = signedIn("A").withCopy(AccountCopy(listOf(AccountList("x", "Food", null, listOf(cafe))), null, null), 2)
        assertEquals(listOf("A"), a.names()); assertEquals(1, a.lists.size)
        assertEquals(a.copy(syncedAt = 3), a.withCopy(AccountCopy(null, null, null), 3))
    }

    @Test fun `each history entry is handed over once`() {
        fun got(vararg at: Long) = AccountCopy(null, null, at.map { AccountRecent("q$it", null, it) })
        val a = GoogleAccount()
        assertEquals(2, a.newRecents(got(5, 9)).size)
        assertEquals(listOf(12L), a.withCopy(got(5, 9), 1).newRecents(got(5, 9, 12)).map { it.at })
    }

    @Test fun `account lists are read-only copies that keep their look and place`() {
        val a = signedIn("Mom").withCopy(AccountCopy(listOf(AccountList("x", "Food", "🍣", listOf(cafe, cafe, pin))), null, null), 2)
        val mine = PlaceList("list:1", "Mine")
        val first = a.mergeInto(listOf(mine), "Labels")
        assertEquals(listOf(GoogleAccount.LABELS_ID, "list:1", "google:x"), first.map { it.id })
        assertEquals("Mom", first[0].places.single().name)
        assertEquals("Cafe, 1 Main St, Davis", first[0].places.single().address)
        assertEquals("one row per place", 2, first[2].places.size)
        assertEquals("try the pie", first[2].places[0].note)
        // Places removed, list renamed and hidden, moved, an icon chosen: only the look holds.
        val edited = listOf(first[2].copy(name = "Mine now", onMap = false, places = listOf(first[2].places[0].copy(icon = "star", name = "x"))), first[0], mine)
        val back = a.mergeInto(edited, "Labels")
        assertEquals(listOf("google:x", GoogleAccount.LABELS_ID, "list:1"), back.map { it.id })
        assertEquals("Food", back[0].name); assertFalse(back[0].onMap)
        assertEquals(listOf("Cafe", "Dropped pin"), back[0].places.map { it.name })
        assertEquals("star", back[0].places[0].icon)
        assertEquals("merging again changes nothing", back, a.mergeInto(back, "Labels"))
        // Signed out, they are gone and the user's own list is untouched.
        assertEquals(listOf(mine), GoogleAccount().mergeInto(back, "Labels"))
    }

    @Test fun `a label entry leads to the place under it`() {
        val a = signedIn("Mom")
        val e = a.toPlaceLists("Labels").single().places.single()
        assertEquals(cafe, a.labeledPlace(e.id, e.name))
        assertNull("the same place from a list is itself", a.labeledPlace(e.id, "Cafe"))
        assertNull(a.labeledPlace("list:1", "Mom"))
    }

    @Test fun `the file round-trips`() {
        val a = signedIn("A").setLabel(cafe, "B", 2).let { it.refused(it.changes.single(), "no") }
        val json = Json { ignoreUnknownKeys = true }
        assertEquals(a, json.decodeFromString<GoogleAccount>(json.encodeToString(a)))
        assertEquals(GoogleAccount(), json.decodeFromString<GoogleAccount>("{}"))
    }

    // Same layouts as Google's answers, with made-up contents.

    @Test fun `reads labels`() {
        fun label(type: Int, name: String?, text: String) = "[[null,null,38.5,-121.7],null,\"$text\",\"$text, CA\",null,[[[$type,null,\"9\"]" + (name?.let { ",\"$it\"" } ?: "") + "]],null,null,null,null,null,null,null,null,[\"0x1:0x2\",\"$text\"]]"
        fun page(next: String) = AccountParsers.labels(AccountParsers.root("[" + "null,".repeat(19) + "[${label(0, null, "1 Main St")},${label(1, null, "2 Main St")},[${label(3, "Mom", "Mom")}]$next]]"))!!
        val p = page(",\"token\"")
        assertEquals(listOf("Home" to true, "Work" to true, "Mom" to false), p.labels.map { it.name to it.fixed })
        assertEquals("token", p.next); assertNull(page("").next)
        assertEquals(AccountPlace("0x1:0x2", "1 Main St", 38.5, -121.7, "1 Main St, CA"), p.labels[0].place)
        assertNull(AccountParsers.labels(AccountParsers.root("[1]")))
    }

    @Test fun `reads history wherever the block sits`() {
        val r = AccountParsers.recents(AccountParsers.root("""[5,{"14":"x","62":["t",[],[["i",1790000000000000,null,["Bar","Bar","1 High St","0x3:0x4",[null,null,1.5,2.5]]],["i",1780000000000000,null,null,["tacos","tacos"]],["i",1770000000000000,null,["Somewhere","Somewhere",null,"0x5:0x6"]]]]}]"""))!!
        assertEquals(listOf("Bar", "tacos", "Somewhere"), r.map { it.text })
        assertEquals(AccountPlace("0x3:0x4", "Bar", 1.5, 2.5, "1 High St"), r[0].place)
        assertEquals(1790000000000L, r[0].at); assertNull(r[2].place)
        assertNull(AccountParsers.recents(AccountParsers.root("[1]")))
        val block = "[\"t\",[],[[\"i\",1780000000000000,null,null,[\"tacos\"]]]]"
        for (m in listOf("[" + "null,".repeat(61) + block + "]", "[5,null,[1],{\"14\":\"x\",\"62\":$block}]"))
            assertEquals(listOf("tacos"), AccountParsers.recents(AccountParsers.root(m))!!.map { it.text })
    }

    @Test fun `reads lists and their places`() {
        val lists = AccountParsers.root(")]}'\n[" + "null,".repeat(29) + """[null,null,null,[[["abc_1",1,[[1],[9]],1,1],null,null,null,"Food","",null,null,null,null,null,null,2,null,null,null,null,"🍣"],[[null,3,[[1]]],null,null,null,"Want to go"]]],[null,null,null,[[["def",1,[[1]]],null,null,null,"Theirs"]]]]""")
        assertTrue(AccountParsers.looksLikeLists(lists)); assertFalse(AccountParsers.looksLikeLists(AccountParsers.root("[1]")))
        val h = AccountParsers.listHeaders(lists)
        assertEquals(listOf(ListHeader("abc_1", 1, listOf(1, 9), "Food", "🍣", 2), ListHeader("def", 1, listOf(1), "Theirs", null, null)), h)
        assertEquals("!1m6!1sabc_1!2e1!3m1!1e1!3m1!1e9!2e2!3e2!4i500!16b1", AccountParsers.listRequest(h[0]))
        val p = AccountParsers.listPlaces(AccountParsers.root("""[[null,null,null,null,"Food",null,null,null,[[null,[null,null,"",null,"1 High St",[null,null,51.5,-0.08],["5221393342495266431","-1674984009386941075"]],"Bar","good"],[null,[null,null,"",null,"",[null,null,1.5,2.5]],"Pin",""],[null,[null,null,"Gone"]]]]]"""))
        assertEquals(listOf("Bar", "Pin"), p.map { it.name })
        assertEquals(-1674984009386941075L, p[0].id!!.substringAfter(":0x").toULong(16).toLong())
        assertEquals("good", p[0].note); assertNull(p[1].id); assertNull(p[1].address)
    }

    @Test(expected = UnexpectedAnswer::class) fun `a web page is not map data`() { AccountParsers.root("<html>") }
}
