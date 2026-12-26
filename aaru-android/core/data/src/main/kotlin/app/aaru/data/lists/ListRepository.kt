package app.aaru.data.lists

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.AddListItem
import app.aaru.api.generated.models.CreateList
import app.aaru.api.generated.models.ListDetail
import app.aaru.api.generated.models.ListOrder
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.RenameList
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.library.ShelfWrites
import app.aaru.data.session.SessionScoped
import app.aaru.rules.holds
import app.aaru.rules.moved
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response

/** The user's lists, in memory only, as on iPhone. One for the app, so every screen shows the same. */
@Singleton
internal class ListRepository @Inject constructor(private val api: DefaultApi, private val writes: ShelfWrites) :
    Lists,
    SessionScoped {
    private val held = MutableStateFlow(HeldLists())

    /** Writes go one at a time: the server takes a list's order whole, so each is made from the one before it. */
    private val turn = Mutex()

    override val index: Flow<ListsIndex> = held.map { it.shownIndex() }.distinctUntilChanged()

    private suspend fun <R, T : Any> read(
        request: suspend () -> Response<R>,
        value: (R) -> T,
        keep: (HeldLists, T) -> HeldLists
    ): CallResult<T> {
        while (true) {
            val before = held.value
            val answer = call(request) { it.body()?.let(value) }
            if (answer !is CallResult.Done) return answer
            val now = held.updateAndGet {
                if (it.session == before.session && it.settled == before.settled) keep(it, answer.value) else it
            }
            if (now.session != before.session || now.settled == before.settled) return answer
        }
    }

    override suspend fun refresh() {
        val session = held.value.session
        held.keep(session) { it.copy(index = it.index.copy(loading = true)) }
        try {
            val answer = read({ api.listLists() }, { it.items }) { now, lists ->
                now.copy(index = now.index.copy(lists = lists, problem = null))
            }
            if (answer is CallResult.Failure) held.keep(session) { it.copy(index = it.index.copy(problem = answer)) }
        } finally {
            held.keep(session) { it.copy(index = it.index.copy(loading = false)) }
        }
    }

    suspend fun read(id: UUID): CallResult<ListDetail> = read({ api.getList(id) }, { it }, HeldLists::with)

    /** Sends it when its turn comes, and shows [change] until then. */
    private suspend fun <R, T : Any> write(
        change: ListChange?,
        request: suspend () -> Response<R>,
        value: (Response<R>) -> T?,
        keep: (HeldLists, T) -> HeldLists
    ): CallResult<T> = writes.outlivingTheScreen {
        val session = held.value.session
        if (change != null) held.keep(session) { it.copy(sending = it.sending + change) }
        val answer = turn.withLock {
            call(request, value).also { answer ->
                held.keep(session) {
                    val done = it.copy(sending = it.sending - setOfNotNull(change), settled = it.settled + 1)
                    if (answer is CallResult.Done) keep(done, answer.value) else done
                }
            }
        }
        // The list may not be what it was thought to be.
        if (change != null && change !is ListChange.Delete && answer is CallResult.Refused) read(change.list)
        answer
    }

    private suspend fun edit(change: ListChange?, request: suspend () -> Response<ListDetail>) =
        write(change, request, { it.body() }, HeldLists::with)

    override suspend fun create(name: String): CallResult<ListDetail> =
        edit(change = null) { api.createList(CreateList(name.trim())) }

    override suspend fun rename(id: UUID, name: String): CallResult<ListDetail> =
        edit(change = null) { api.renameList(id, RenameList(name.trim())) }

    override suspend fun delete(id: UUID): CallResult<Unit> =
        write(ListChange.Delete(id), { api.deleteList(id) }, { }) { now, _ -> now.without(id) }

    override suspend fun holding(ref: MediaRef): CallResult<Set<UUID>> {
        if (held.value.index.lists == null) refresh()
        val index = held.value.index
        val lists = index.lists ?: return index.problem ?: CallResult.Refused(null)
        val answers = coroutineScope { lists.filter { it.itemCount > 0 }.map { async { read(it.id) } }.awaitAll() }
        val read = answers.filterIsInstance<CallResult.Done<ListDetail>>().map { it.value }
        // One that was not read may have it too.
        return answers.firstNotNullOfOrNull { it as? CallResult.Failure }
            ?: CallResult.Done(read.filter { it.holds(ref) }.mapTo(mutableSetOf()) { it.id })
    }

    /** One list's part, apart so neither has more to it than one can take in. */
    internal inner class Pages : ListPages {
        override fun list(id: UUID): Flow<ListDetail?> = held.map { it.shown(id) }.distinctUntilChanged()

        override suspend fun read(id: UUID) = this@ListRepository.read(id)

        override suspend fun add(id: UUID, ref: MediaRef) = edit(change = null) {
            api.addListItem(id, AddListItem(ref))
        }

        override suspend fun remove(id: UUID, title: UUID) =
            edit(ListChange.Remove(id, title)) { api.removeListItem(id, title) }

        override suspend fun move(id: UUID, title: UUID, before: UUID?) = edit(ListChange.Move(id, title, before)) {
            // Every title on the list, as the server has it: it takes nothing less.
            val items = held.value.details[id]?.items.orEmpty().moved(title, before)
            api.reorderList(id, ListOrder(items.map { it.title.id }))
        }
    }

    override fun reset(): Unit = held.update { HeldLists(session = it.session + 1) }
}

/** Changes nothing once the user it was for has signed out. */
private fun MutableStateFlow<HeldLists>.keep(session: Int, change: (HeldLists) -> HeldLists) =
    update { if (it.session == session) change(it) else it }
