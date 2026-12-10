package app.ticked

import app.ticked.data.AppData
import app.ticked.data.Checklist
import app.ticked.data.HistoryLimit
import app.ticked.data.Item
import app.ticked.data.ListStyle
import app.ticked.data.Section
import app.ticked.data.progressOf
import app.ticked.logic.Ops
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OpsTest {

    private fun sample(): AppData {
        val travel = Checklist(
            "t", "Travel", "luggage", 0, ListStyle.NORMAL,
            listOf(
                Section("s1", "Errands", listOf(Item("a", "Fill the tank"), Item("b", "Buy a map"))),
                Section("s2", "Clothes", listOf(Item("c", "Socks"))),
            ),
        )
        val evac = Checklist("e", "Go bag", "fire", 6, ListStyle.EMERGENCY, listOf(Section("s3", "", listOf(Item("x", "Leash")))))
        return AppData(lists = listOf(travel, evac))
    }

    @Test fun startRunIsIdempotentPerList() {
        val d1 = Ops.startRun(sample(), "t", " Japan ", "2026-12-18", 1000, "r1")
        assertEquals("Japan", d1.runFor("t")!!.name)
        val d2 = Ops.startRun(d1, "t", "Other", null, 2000, "r2")
        assertSame(d1, d2)
        assertSame(d1, Ops.startRun(d1, "missing", "", null, 0, "r3"))
    }

    @Test fun toggleAndProgress() {
        var d = Ops.startRun(sample(), "t", "", null, 0, "r")
        d = Ops.toggle(d, "t", "a")
        d = Ops.toggle(d, "t", "c")
        assertEquals(2, progressOf(d.list("t")!!, d.runFor("t")).done)
        d = Ops.toggle(d, "t", "a")
        val p = progressOf(d.list("t")!!, d.runFor("t"))
        assertEquals(1, p.done); assertEquals(3, p.total); assertFalse(p.complete)
    }

    @Test fun finishFilesHistoryAndResets() {
        var d = Ops.startRun(sample(), "t", "Japan", "2026-12-18", 1_000, "r")
        listOf("a", "b", "c").forEach { d = Ops.toggle(d, "t", it) }
        assertTrue(progressOf(d.list("t")!!, d.runFor("t")).complete)
        d = Ops.finishRun(d, "t", 61_000, "h1")
        assertNull(d.runFor("t"))
        val h = d.history.single()
        assertEquals("Japan", h.name); assertEquals(3, h.done); assertEquals(3, h.total); assertEquals("Travel", h.listName)
        assertEquals(0, progressOf(d.list("t")!!, d.runFor("t")).done)
        // A new run starts clean.
        d = Ops.startRun(d, "t", "", null, 70_000, "r2")
        assertTrue(d.runFor("t")!!.checked.isEmpty())
    }

    @Test fun historyIsCapped() {
        var d = sample()
        repeat(HistoryLimit + 5) { i ->
            d = Ops.startRun(d, "e", "", null, i.toLong(), "r$i")
            d = Ops.finishRun(d, "e", i.toLong() + 1, "h$i")
        }
        assertEquals(HistoryLimit, d.history.size)
        assertEquals("h${HistoryLimit + 4}", d.history.first().id)
    }

    @Test fun editsShowUpInARunningRunAndDeletesDropTicks() {
        var d = Ops.startRun(sample(), "t", "", null, 0, "r")
        d = Ops.toggle(d, "t", "c")
        d = Ops.addItem(d, "t", "s2", "  Hat ", "hat")
        assertEquals(4, progressOf(d.list("t")!!, d.runFor("t")).total)
        assertEquals("Hat", d.list("t")!!.sections[1].items.last().text)
        d = Ops.deleteItem(d, "t", "c")
        assertFalse("c" in d.runFor("t")!!.checked)
        d = Ops.toggle(d, "t", "a")
        d = Ops.deleteSection(d, "t", "s1")
        assertTrue(d.runFor("t")!!.checked.isEmpty())
        assertEquals(1, d.list("t")!!.sections.size)
    }

    @Test fun blankItemsAreIgnored() {
        val d = sample()
        assertSame(d, Ops.addItem(d, "t", "s1", "   ", "z"))
        assertSame(d, Ops.editItem(d, "t", "a", " ", ""))
    }

    @Test fun applyOrderMovesItemsAcrossGroups() {
        val d = sample()
        // Move Socks (c) to the top of Errands, and Fill the tank (a) into Clothes.
        val order = listOf("s:s1", "i:c", "i:b", "s:s2", "i:a")
        val l = Ops.applyOrder(d, "t", order).list("t")!!
        assertEquals(listOf("c", "b"), l.sections[0].items.map { it.id })
        assertEquals(listOf("a"), l.sections[1].items.map { it.id })
    }

    @Test fun applyOrderRefusesBadOrders() {
        val d = sample()
        assertSame(d, Ops.applyOrder(d, "t", listOf("i:a", "s:s1", "i:b", "s:s2", "i:c"))) // item above the first group
        assertSame(d, Ops.applyOrder(d, "t", listOf("s:s1", "i:a", "s:s2", "i:c"))) // dropped b
        assertSame(d, Ops.applyOrder(d, "t", listOf("s:s1", "i:a", "i:b", "s:s2", "i:c", "i:zz"))) // unknown key
    }

    @Test fun onlyOneEmergencyList() {
        var d = Ops.updateListMeta(sample(), "t", "Travel", "luggage", 0, ListStyle.EMERGENCY)
        assertEquals("t", d.emergencyList()!!.id)
        assertEquals(ListStyle.NORMAL, d.list("e")!!.style)
        d = Ops.addList(d, Checklist("n", "New", "fire", 6, ListStyle.EMERGENCY, emptyList()))
        assertEquals(listOf("n"), d.lists.filter { it.style == ListStyle.EMERGENCY }.map { it.id })
    }

    @Test fun deleteListDropsItsRunAndMoveListReorders() {
        var d = Ops.startRun(sample(), "t", "", null, 0, "r")
        d = Ops.moveList(d, "e", -1)
        assertEquals(listOf("e", "t"), d.lists.map { it.id })
        assertSame(d, Ops.moveList(d, "e", -1))
        d = Ops.deleteList(d, "t")
        assertTrue(d.runs.isEmpty())
        assertEquals(listOf("e"), d.lists.map { it.id })
    }

    @Test fun moveSectionAndRename() {
        var d = Ops.moveSection(sample(), "t", "s2", -1)
        assertEquals(listOf("s2", "s1"), d.list("t")!!.sections.map { it.id })
        d = Ops.renameSection(d, "t", "s2", " Wear ")
        assertEquals("Wear", d.list("t")!!.sections[0].title)
    }

    @Test fun uncheckAllAndDiscard() {
        var d = Ops.startRun(sample(), "t", "", null, 0, "r")
        d = Ops.toggle(d, "t", "a")
        d = Ops.uncheckAll(d, "t")
        assertTrue(d.runFor("t")!!.checked.isEmpty())
        d = Ops.discardRun(d, "t")
        assertNull(d.runFor("t"))
        assertTrue(d.history.isEmpty())
    }
}
