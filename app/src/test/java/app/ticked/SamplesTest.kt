package app.ticked

import app.ticked.data.AppData
import app.ticked.data.ListColorCount
import app.ticked.data.ListStyle
import app.ticked.data.Samples
import app.ticked.logic.Ops
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SamplesTest {

    @Test fun samplesHaveOneEmergencyListAndUniqueIds() {
        val lists = Samples.lists()
        assertEquals(1, lists.count { it.style == ListStyle.EMERGENCY })
        val ids = lists.map { it.id } + lists.flatMap { l -> l.sections.map { it.id } + l.sections.flatMap { s -> s.items.map { it.id } } }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(lists.all { it.itemCount > 0 && it.color in 0 until ListColorCount })
    }

    @Test fun samplesOnlyFillAnEmptyApp() {
        val filled = Ops.addSamples(AppData(), Samples.lists())
        assertEquals(3, filled.lists.size)
        assertSame(filled, Ops.addSamples(filled, Samples.lists()))
    }
}
