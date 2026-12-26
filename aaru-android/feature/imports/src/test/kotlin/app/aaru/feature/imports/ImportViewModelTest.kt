package app.aaru.feature.imports

import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportRow.Outcome
import app.aaru.data.CallResult
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ImportViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val plans = FakePlans(plan)
    private val imports = FakeImports()
    private val library = FakeLibrary()

    private fun TestScope.model() =
        ImportViewModel(plan.job.id, plans, imports, library).also { it.state.launchIn(backgroundScope) }

    @Test
    fun `it is read again once the server is done with it`() = runTest(main.dispatcher) {
        plans.held.value = ImportDetail(running, emptyList())
        imports.onSettled = { plans.held.value = plan }
        model().watch()
        assertEquals(listOf("read", "read"), plans.asked)
        assertEquals(listOf("settled"), imports.asked)
    }

    @Test
    fun `an import that did not come says why, and is asked for again`() = runTest(main.dispatcher) {
        plans.held.value = null
        plans.failure = CallResult.Offline
        val model = model()
        model.watch()
        assertEquals(CallResult.Offline, model.state.value.problem)
        plans.failure = null
        plans.held.value = plan
        model.watch()
        assertNull(model.state.value.problem)
    }

    @Test
    fun `its rows are by what becomes of them, the ones that need the user first`() = runTest(main.dispatcher) {
        val sections = model().state.value.sections
        assertEquals(listOf(Outcome.unmatched, Outcome.create, Outcome.update), sections.map { it.outcome })
        assertEquals(listOf(1, 2, 1), sections.map { it.kept })
        assertEquals(listOf(1, 0, 0), sections.map { it.guessable })
        assertEquals(listOf(false, true, false), sections.map { it.canTick })
        val many = List(MOST_ROWS + 1) { row(it, "Row $it", Outcome.create) }
        val section = ImportState(plan.copy(rows = many)).sections.single()
        assertEquals(MOST_ROWS to MOST_ROWS + 1, section.rows.size to section.all)
        val after = ImportState(plan.copy(job = imported)).sections
        assertEquals("nothing is guessed at once it is in", 0, after.first().guessable)
    }

    @Test
    fun `approving says so, with the way back`() = runTest(main.dispatcher) {
        val model = model()
        plans.gate = CompletableDeferred()
        model.decided.test {
            model.approve()
            model.approve()
            assertTrue(model.state.value.deciding)
            assertFalse(model.state.value.canApprove)
            plans.gate.complete(Unit)
            assertEquals(Decided.Approved(imported), awaitItem())
            assertEquals(listOf("approve"), plans.asked)
            model.undo(UUID(0, 7))
            assertEquals(Decided.Undone, awaitItem())
            assertEquals(listOf(UUID(0, 7)), library.undone)
        }
    }

    @Test
    fun `a plan that is discarded takes its page with it, unless it was refused`() = runTest(main.dispatcher) {
        val model = model()
        model.decided.test {
            plans.failure = CallResult.Refused("Not now.")
            model.discard()
            assertEquals(Decided.Failed(CallResult.Refused("Not now.")), awaitItem())
            plans.failure = null
            model.discard()
            assertEquals(Decided.Gone, awaitItem())
            model.undoListens()
            assertEquals(Decided.Gone, awaitItem())
        }
    }

    @Test
    fun `a tick shows at once, and is as it was when it is refused`() = runTest(main.dispatcher) {
        val model = model()
        fun leftOut() = model.state.value.detail?.rows?.first { it.index == club.index }?.leftOut
        plans.gate = CompletableDeferred()
        plans.failure = CallResult.Offline
        model.decided.test {
            model.leaveOut(club, true)
            assertEquals(true, leftOut())
            assertFalse("every row there is a say over is left out", model.state.value.canApprove)
            plans.gate.complete(Unit)
            assertEquals(Decided.Failed(CallResult.Offline), awaitItem())
            assertNull(leftOut())
            assertTrue(model.state.value.canApprove)
        }
        assertEquals(listOf("leave out 2 true"), plans.asked)
    }

    @Test
    fun `Match all asks for as long as fewer are left`() = runTest(main.dispatcher) {
        plans.held.value = plan.copy(rows = List(5) { lost.copy(index = it) })
        plans.left += listOf(3, 0)
        val model = model()
        model.decided.test {
            plans.gate = CompletableDeferred()
            model.guess()
            assertEquals(Guessing(0, 5), model.state.value.guessing)
            plans.gate.complete(Unit)
            assertNull(model.state.value.guessing)
            assertEquals(listOf("guess", "guess"), plans.asked)
            expectNoEvents()
            plans.left += listOf(4, 4)
            model.guess()
            assertEquals(Decided.CatalogSilent, awaitItem())
            assertEquals(4, plans.asked.size)
        }
    }
}
