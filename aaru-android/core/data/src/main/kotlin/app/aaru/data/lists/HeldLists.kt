package app.aaru.data.lists

import app.aaru.api.generated.models.ListDetail
import app.aaru.api.generated.models.ListItem
import app.aaru.api.generated.models.ListSummary
import app.aaru.rules.moved
import java.util.UUID

/** A change that shows before the server has it. A class of its own, so two alike are still two. */
internal sealed interface ListChange {
    val list: UUID

    class Delete(override val list: UUID) : ListChange

    class Remove(override val list: UUID, val title: UUID) : ListChange

    class Move(override val list: UUID, val title: UUID, val before: UUID?) : ListChange
}

/**
 * The lists in memory.
 *
 * @property session counts the sign-ins. What was asked for in one is dropped when its answer comes in another.
 * @property details each list that was opened, as the server last gave it.
 * @property sending what is on its way, in the order it was made.
 * @property settled the writes that ended either way. A read that began before the last one is too old.
 */
internal data class HeldLists(
    val session: Int = 0,
    val index: ListsIndex = ListsIndex(),
    val details: Map<UUID, ListDetail> = emptyMap(),
    val sending: List<ListChange> = emptyList(),
    val settled: Int = 0
) {
    fun shownIndex(): ListsIndex {
        val going = sending.filterIsInstance<ListChange.Delete>().map { it.list }
        return index.copy(lists = index.lists?.filterNot { it.id in going })
    }

    fun shown(id: UUID): ListDetail? = details[id]?.let { list ->
        list.copy(items = sending.filter { it.list == id }.fold(list.items) { items, change -> items.with(change) })
    }

    private fun List<ListItem>.with(change: ListChange): List<ListItem> = when (change) {
        is ListChange.Move -> moved(change.title, change.before)
        is ListChange.Remove -> filterNot { it.title.id == change.title }
        is ListChange.Delete -> this
    }

    /** The list as the server gave it, and its line in the index. A new one goes where the server puts it: last. */
    fun with(detail: ListDetail): HeldLists {
        val line = with(detail) { ListSummary(id, name, items.size, createdAt, updatedAt) }
        val lists = index.lists?.let { all ->
            if (all.any { it.id == detail.id }) all.map { if (it.id == detail.id) line else it } else all + line
        }
        return copy(index = index.copy(lists = lists), details = details + (detail.id to detail))
    }

    fun without(id: UUID): HeldLists =
        copy(index = index.copy(lists = index.lists?.filterNot { it.id == id }), details = details - id)
}
