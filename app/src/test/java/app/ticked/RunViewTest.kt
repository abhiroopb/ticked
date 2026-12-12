package app.ticked

import app.ticked.data.AppData
import app.ticked.data.Checklist
import app.ticked.data.Codec
import app.ticked.data.Item
import app.ticked.data.ListStyle
import app.ticked.data.Section
import app.ticked.logic.Ops
import app.ticked.logic.RunView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunViewTest {

    private val items = listOf(Item("a", "Passport"), Item("b", "Charger"), Item("c", "Socks"))
    private fun list(hide: Boolean = false) = Checklist(
        "t", "Travel", "luggage", 0, ListStyle.NORMAL,
        listOf(Section("s1", "Bag", items), Section("s2", "Car", listOf(Item("d", "Fill the tank")))),
        hideCompleted = hide,
    )

    @Test fun tickedRowsSinkWhenShown() {
        assertEquals(listOf("a", "c", "b"), RunView.rows(items, setOf("b"), hideCompleted = false, keepOrder = false).map { it.id })
    }

    @Test fun keepOrderLeavesRowsInPlace() {
        assertEquals(listOf("a", "b", "c"), RunView.rows(items, setOf("a"), hideCompleted = false, keepOrder = true).map { it.id })
    }

    @Test fun hideCompletedLeavesTickedRowsOut() {
        assertEquals(listOf("a", "c"), RunView.rows(items, setOf("b"), hideCompleted = true, keepOrder = false).map { it.id })
        // The emergency list and TalkBack keep their order, and hiding still applies.
        assertEquals(listOf("b", "c"), RunView.rows(items, setOf("a"), hideCompleted = true, keepOrder = true).map { it.id })
        assertTrue(RunView.rows(items, setOf("a", "b", "c"), hideCompleted = true, keepOrder = false).isEmpty())
    }

    @Test fun hiddenCountCountsOnlyThisListsSettledTicks() {
        assertEquals(0, RunView.hiddenCount(list(hide = false), setOf("a", "b")))
        assertEquals(3, RunView.hiddenCount(list(hide = true), setOf("a", "b", "d")))
        // A tick left over from a deleted item is not counted.
        assertEquals(1, RunView.hiddenCount(list(hide = true), setOf("a", "gone")))
    }

    @Test fun choiceIsPerListAndSurvivesARun() {
        val other = Checklist("o", "Beach", "beach", 3, ListStyle.NORMAL, listOf(Section("s3", "", listOf(Item("x", "Towel")))))
        var d = AppData(lists = listOf(list(), other))
        d = Ops.setHideCompleted(d, "t", true)
        assertTrue(d.list("t")!!.hideCompleted)
        assertFalse(d.list("o")!!.hideCompleted)
        d = Ops.startRun(d, "t", "", null, 0, "r")
        d = Ops.toggle(d, "t", "a")
        d = Ops.finishRun(d, "t", 1, "h")
        assertTrue("finishing a run keeps the list's choice", d.list("t")!!.hideCompleted)
        d = Ops.setHideCompleted(d, "t", false)
        assertFalse(d.list("t")!!.hideCompleted)
    }

    @Test fun backupKeepsTheChoiceAndOlderBackupsReadAsShown() {
        val d = AppData(lists = listOf(list(hide = true), list(hide = false).copy(id = "u", sections = emptyList())))
        val text = Codec.encode(d)
        assertEquals(d, Codec.decode(text))
        // Written only when on, so lists with nothing hidden keep the 1.1.0 shape.
        assertEquals(1, Regex("hideCompleted").findAll(text).count())
        val old = Codec.decode("""{"format":"ticked-backup","lists":[{"id":"t","name":"Travel","sections":[]}]}""")
        assertFalse(old.lists.single().hideCompleted)
    }
}
