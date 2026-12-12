package app.ticked.logic

import app.ticked.data.Checklist
import app.ticked.data.Item

/**
 * Which rows a run screen shows, as pure functions so the tests can check them. [settled] is the set of ticks the screen
 * has caught up with: a fresh tick joins it a moment later, so a row never jumps or vanishes from under a thumb.
 */
object RunView {

    /**
     * The rows of one group, in screen order. Settled ticks sink to the bottom unless [keepOrder] (the emergency list and
     * TalkBack keep rows where they are). With [hideCompleted] they are left out instead.
     */
    fun rows(items: List<Item>, settled: Set<String>, hideCompleted: Boolean, keepOrder: Boolean): List<Item> = when {
        hideCompleted -> items.filter { it.id !in settled }
        keepOrder -> items
        else -> items.filter { it.id !in settled } + items.filter { it.id in settled }
    }

    /** How many ticked rows "Hide completed" is keeping off the screen right now. */
    fun hiddenCount(list: Checklist, settled: Set<String>): Int =
        if (!list.hideCompleted) 0 else list.sections.sumOf { s -> s.items.count { it.id in settled } }
}
