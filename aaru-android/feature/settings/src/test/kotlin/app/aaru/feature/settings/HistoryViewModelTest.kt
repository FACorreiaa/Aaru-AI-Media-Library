package app.aaru.feature.settings

import app.aaru.api.generated.models.Action
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.history.Journal
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.rules.NowItem
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class Written : Journal {
        var answer: CallResult<List<Action>> = CallResult.Done(actions)
        var reads = 0

        override suspend fun actions(): CallResult<List<Action>> {
            reads++
            return answer
        }
    }

    private class Undoes : Library {
        override val shelf = MutableStateFlow(Shelf())
        val undone = mutableListOf<UUID>()
        var gate = CompletableDeferred(Unit)
        var answer: CallResult<Unit> = CallResult.Done(Unit)

        override suspend fun undo(action: UUID): CallResult<Unit> {
            undone += action
            gate.await()
            return answer
        }

        override suspend fun sync() = error("undo does")
        override suspend fun add(hit: CatalogHit, status: LibraryStatus) = error("not from History")
        override suspend fun write(item: NowItem, step: NowWrite) = error("not from History")
        override suspend fun markWatched(entry: LibraryEntry) = error("not from History")
        override suspend fun remove(id: UUID) = error("not from History")
        override suspend fun watching() = error("not from History")
    }

    private val journal = Written()
    private val library = Undoes()
    private val model by lazy { HistoryViewModel(journal, library) }
    private val state get() = model.state.value

    @Test
    fun `one undo at a time, and the list is read again after it`() = runTest(main.dispatcher) {
        model.refresh()
        library.gate = CompletableDeferred()
        model.noted.test {
            model.undo(removed)
            model.undo(imported)
            assertEquals(removed.id, state.undoing)
            library.gate.complete(Unit)
            assertEquals(Noted.Undone, awaitItem())
        }
        assertEquals(listOf(removed.id), library.undone)
        assertNull(state.undoing)
        assertEquals(2, journal.reads)
    }

    @Test
    fun `an undo and what is undone already offer none`() = runTest(main.dispatcher) {
        actions.filterNot { it.canUndo }.forEach(model::undo)
        assertEquals(listOf(2L, 3L), actions.filterNot { it.canUndo }.map { it.id.leastSignificantBits })
        assertEquals(emptyList<UUID>(), library.undone)
    }

    @Test
    fun `undone elsewhere already says so, and shows it`() = runTest(main.dispatcher) {
        model.refresh()
        val why = CallResult.Refused("That action was already undone.")
        library.answer = why
        model.noted.test {
            model.undo(removed)
            assertEquals(Noted.Failed(why, undoing = true), awaitItem())
        }
        assertEquals(2, journal.reads)
    }

    @Test
    fun `a failure takes the page only when there is nothing on it`() = runTest(main.dispatcher) {
        journal.answer = CallResult.Offline
        model.refresh()
        assertEquals(CallResult.Offline, state.failed)
        journal.answer = CallResult.Done(actions)
        model.refresh()
        assertNull(state.failed)
        journal.answer = CallResult.Offline
        model.noted.test {
            model.refresh()
            assertEquals(Noted.Failed(CallResult.Offline, undoing = false), awaitItem())
        }
        assertEquals(actions, state.actions)
        assertNull(state.failed)
        assertFalse(state.loading)
    }
}
