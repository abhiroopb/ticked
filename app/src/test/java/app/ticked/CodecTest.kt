package app.ticked

import app.ticked.data.AppData
import app.ticked.data.Checklist
import app.ticked.data.Codec
import app.ticked.data.HistoryEntry
import app.ticked.data.Item
import app.ticked.data.ListStyle
import app.ticked.data.Loaded
import app.ticked.data.Run
import app.ticked.data.Section
import app.ticked.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CodecTest {

    @get:Rule val tmp = TemporaryFolder()

    private val data = AppData(
        lists = listOf(
            Checklist(
                "t", "Travel", "luggage", 1, ListStyle.NORMAL,
                listOf(Section("s1", "Errands", listOf(Item("a", "Buy stamps", "https://example.com/stamps"), Item("b", "Socks")))),
            ),
            Checklist("e", "Go bag", "fire", 6, ListStyle.EMERGENCY, listOf(Section("s2", "", listOf(Item("x", "Leash"))))),
        ),
        runs = listOf(Run("r", "t", "Japan", "2026-12-18", 5, setOf("a"))),
        history = listOf(HistoryEntry("h", "e", "Go bag", "fire", "", null, 1, 2, 1, 1)),
    )

    @Test fun roundTrip() {
        assertEquals(data, Codec.decode(Codec.encode(data)))
    }

    @Test fun refusesOtherFiles() {
        assertThrows(Codec.NotABackup::class.java) { Codec.decode("not json") }
        assertThrows(Codec.NotABackup::class.java) { Codec.decode("""{"notes":[]}""") }
        assertThrows(Codec.NotABackup::class.java) { Codec.decode("""{"format":"ticked-backup","version":99,"lists":[]}""") }
        assertThrows(Codec.NotABackup::class.java) { Codec.decode("""{"format":"ticked-backup","lists":{}}""") }
        assertThrows(Codec.NotABackup::class.java) { Codec.decode("""{"format":"ticked-backup","lists":null}""") }
        assertThrows(Codec.NotABackup::class.java) { Codec.decode("""{"format":"ticked-backup","lists":[1,2]}""") }
        assertEquals(0, Codec.decode("""{"format":"ticked-backup","lists":[]}""").lists.size)
    }

    @Test fun lenientReadFillsGaps() {
        var n = 0
        val d = Codec.decode(
            """{"format":"ticked-backup","lists":[{"name":"Ski trip","sections":[{"items":[{"text":"Helmet"},{"text":"  "},{"id":"dup","text":"Boots"},{"id":"dup","text":"Gloves"}]}]}],
               "runs":[{"listId":"nope","checked":["x"]}]}""",
        ) { "gen${n++}" }
        val l = d.lists.single()
        assertEquals("checklist", l.icon)
        assertEquals(listOf("Helmet", "Boots", "Gloves"), l.sections.single().items.map { it.text })
        assertEquals(3, l.sections.single().items.map { it.id }.toSet().size)
        assertTrue(d.runs.isEmpty()) // a run for a list that is not there is dropped
    }

    @Test fun nullsReadAsMissingAndOneEmergencyList() {
        val d = Codec.decode(
            """{"format":"ticked-backup","lists":[
                 {"id":null,"name":null,"style":"emergency","sections":[]},
                 {"id":"b","name":"Second","style":"emergency","sections":[]}]}""",
        )
        assertEquals("Untitled list", d.lists[0].name)
        assertTrue(d.lists[0].id != "null")
        assertEquals(listOf(ListStyle.EMERGENCY, ListStyle.NORMAL), d.lists.map { it.style })
    }

    @Test fun nullDateStaysNull() {
        val d = Codec.decode(Codec.encode(data.copy(runs = listOf(Run("r", "t", "", null, 0, emptySet())))))
        assertNull(d.runs.single().date)
    }

    @Test fun storeSavesAndLoads() {
        val f = File(tmp.root, "ticked.json")
        val s = Store(f)
        assertEquals(Loaded(AppData()), s.load())
        s.save(data)
        assertEquals(Loaded(data), Store(f).load())
        s.keepBeforeRestore()
        assertEquals(f.readText(), File(tmp.root, "ticked.json.before-restore").readText())
    }

    @Test fun storeSetsAsideAnUnreadableFile() {
        val f = File(tmp.root, "ticked.json")
        f.writeText("{broken")
        val got = Store(f).load()
        assertEquals(AppData(), got.data)
        assertTrue(got.setAside!!.name.startsWith("ticked.json.unreadable-"))
        assertTrue(tmp.root.listFiles()!!.any { it.name.startsWith("ticked.json.unreadable-") })
        assertEquals("{broken", f.readText()) // the original is not overwritten by a load
    }
}
