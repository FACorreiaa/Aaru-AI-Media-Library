package app.aaru.feature.home

import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.data.CallResult
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RequestsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val requests = FakeRequests(catchUp, removal)
    private val library = FakeLibrary()
    private val model by lazy { RequestsViewModel(requests, library, LibraryActions(library)) }

    @Test
    fun `a yes is sent once, says what was applied, and can be taken back`() = runTest(main.dispatcher) {
        requests.gate = CompletableDeferred()
        model.state.launchIn(backgroundScope)
        model.said.test {
            model.answer(catchUp, approved = true)
            model.answer(catchUp, approved = true)
            assertEquals(RequestsState(listOf(catchUp, removal), setOf(catchUp.id)), model.state.value)
            requests.gate.complete(Unit)
            assertEquals(Said.Applied("Add 2 titles, mark 1 episode", applied), awaitItem())
            assertEquals(listOf("approve"), requests.asked)
            assertEquals(listOf(catchUp.ended(Status.applied), removal), model.state.value.requests)
            model.undo(applied)
            assertEquals(Said.Undone, awaitItem())
            assertEquals(listOf("undo $applied"), library.asked)
            assertEquals("undone $applied", requests.asked.last())
        }
    }

    @Test
    fun `what changed nothing is said by the card alone`() = runTest(main.dispatcher) {
        model.state.launchIn(backgroundScope)
        model.said.test {
            requests.ends = Status.denied
            model.answer(removal, approved = false)
            requests.ends = Status.stale
            model.answer(catchUp, approved = true)
            assertEquals(listOf("refuse", "approve"), requests.asked)
            assertEquals(listOf(Status.stale, Status.denied), model.state.value.requests.map { it.status })
            expectNoEvents()
        }
    }

    @Test
    fun `an answer that was not taken says why, and the request waits`() = runTest(main.dispatcher) {
        model.state.launchIn(backgroundScope)
        requests.failure = CallResult.Offline
        model.said.test {
            model.answer(catchUp, approved = true)
            assertEquals(Said.Failed(CallResult.Offline), awaitItem())
            assertEquals(RequestsState(listOf(catchUp, removal)), model.state.value)
        }
    }

    @Test
    fun `an undo that failed leaves the request as applied`() = runTest(main.dispatcher) {
        library.undoFails = CallResult.Offline
        model.said.test {
            model.undo(applied)
            assertEquals(Said.Failed(CallResult.Offline), awaitItem())
            assertEquals(emptyList<String>(), requests.asked)
        }
    }

    @Test
    fun `they are read when asked`() = runTest(main.dispatcher) {
        model.refresh()
        assertEquals(listOf("refresh"), requests.asked)
    }
}
