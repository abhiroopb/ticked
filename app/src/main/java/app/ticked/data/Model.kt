package app.ticked.data

/** How a list looks when it runs. EMERGENCY lists get the big, high-contrast screen and a home-screen button. */
enum class ListStyle { NORMAL, EMERGENCY }

data class Item(val id: String, val text: String, val note: String = "")

data class Section(val id: String, val title: String, val items: List<Item>)

/**
 * A saved checklist. [color] indexes [ListColors]. A list keeps its sections in order, and each section keeps its items.
 * [hideCompleted] is the run screen's "Hide completed" choice, remembered per list and kept across runs.
 */
data class Checklist(
    val id: String,
    val name: String,
    val icon: String,
    val color: Int,
    val style: ListStyle,
    val sections: List<Section>,
    val hideCompleted: Boolean = false,
) {
    val itemCount: Int get() = sections.sumOf { it.items.size }
    fun allItemIds(): Set<String> = sections.flatMapTo(HashSet()) { s -> s.items.map { it.id } }
}

/**
 * A run of a list: one trip, one evacuation, one weekend. It points at its list and stores only what was ticked, so an
 * edit to the list mid-trip shows up in the run straight away and ticks stay where they are. One run per list at a time.
 */
data class Run(
    val id: String,
    val listId: String,
    val name: String,
    /** ISO date (yyyy-MM-dd) the person picked, or null. */
    val date: String?,
    val startedAt: Long,
    val checked: Set<String>,
)

/** A finished run, kept as a short record. The list itself is clean again once its run is finished. */
data class HistoryEntry(
    val id: String,
    val listId: String,
    val listName: String,
    val icon: String,
    val name: String,
    val date: String?,
    val startedAt: Long,
    val finishedAt: Long,
    val done: Int,
    val total: Int,
)

data class AppData(
    val lists: List<Checklist> = emptyList(),
    val runs: List<Run> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
) {
    fun list(id: String): Checklist? = lists.firstOrNull { it.id == id }
    fun runFor(listId: String): Run? = runs.firstOrNull { it.listId == listId }
    fun emergencyList(): Checklist? = lists.firstOrNull { it.style == ListStyle.EMERGENCY }
}

/** Ticks that still match an item in the list, and the total, for a progress figure. */
data class Progress(val done: Int, val total: Int) {
    val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
    val complete: Boolean get() = total > 0 && done >= total
}

fun progressOf(list: Checklist, run: Run?): Progress {
    if (run == null) return Progress(0, list.itemCount)
    val ids = list.allItemIds()
    return Progress(run.checked.count { it in ids }, ids.size)
}

/** Number of list colours the UI offers; [Checklist.color] is kept inside 0 until this. */
const val ListColorCount = 7

/** Most finished runs kept in history. */
const val HistoryLimit = 30
