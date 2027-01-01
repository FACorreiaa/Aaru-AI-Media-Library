package app.aaru.feature.title

import app.aaru.data.CallResult
import app.aaru.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TreeViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val relations = FakeRelations()
    private val model = TreeViewModel(duneTitle, relations)
    private val now get() = model.state.value

    @Test
    fun `opening the page reads the tree and opens no sheet`() = runTest(main.dispatcher) {
        model.refresh()
        advanceUntilIdle()
        assertEquals(TreeState(duneTree), now)
        assertEquals(listOf("tree 5"), relations.asked)
    }

    @Test
    fun `a finish opens the tree as it is now, once`() = runTest(main.dispatcher) {
        model.refresh()
        advanceUntilIdle()
        val lit = duneTree.copy(branches = duneTree.branches.take(1))
        relations.tree = CallResult.Done(lit)
        model.finished { true }
        advanceUntilIdle()
        assertEquals(TreeState(lit, opened = true), now)
        model.close()
        model.refresh()
        advanceUntilIdle()
        assertFalse("coming back to the page", now.opened)
    }

    @Test
    fun `a finish undone before the tree came opens nothing, then or later`() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>().also { relations.gates["tree 5"] = it }
        var finished = true
        model.finished { finished }
        runCurrent()
        finished = false
        gate.complete(Unit)
        advanceUntilIdle()
        finished = true
        model.refresh()
        advanceUntilIdle()
        assertEquals(TreeState(duneTree), now)
    }

    @Test
    fun `a finish still opens when the page is read again before its tree came`() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>().also { relations.gates["tree 5"] = it }
        model.finished { true }
        runCurrent()
        model.refresh()
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(now.opened)
    }

    @Test
    fun `a sheet whose tree is gone is closed, and stays so when the tree is back`() = runTest(main.dispatcher) {
        model.finished { true }
        advanceUntilIdle()
        relations.tree = CallResult.Done(duneTree.copy(branches = emptyList()))
        model.refresh()
        advanceUntilIdle()
        relations.tree = CallResult.Done(duneTree)
        model.refresh()
        advanceUntilIdle()
        assertEquals(TreeState(duneTree), now)
    }

    @Test
    fun `a title that leads nowhere has no tree to open`() = runTest(main.dispatcher) {
        relations.tree = CallResult.Done(duneTree.copy(branches = emptyList()))
        model.finished { true }
        advanceUntilIdle()
        assertEquals(TreeState(), now)
    }

    @Test
    fun `a read that fails says nothing, and leaves the tree there was`() = runTest(main.dispatcher) {
        relations.tree = CallResult.Offline
        model.refresh()
        advanceUntilIdle()
        assertNull(now.tree)
        relations.tree = CallResult.Done(duneTree)
        model.refresh()
        advanceUntilIdle()
        relations.tree = CallResult.Refused(null)
        model.refresh()
        advanceUntilIdle()
        assertEquals(duneTree, now.tree)
    }

    @Test
    fun `a tree that is not all there is asked for once more, and does not open again`() = runTest(main.dispatcher) {
        relations.tree = CallResult.Done(duneTree.copy(partial = true))
        model.finished { true }
        runCurrent()
        assertTrue("what there is shows meanwhile", now.opened)
        model.close()
        advanceTimeBy(4_900)
        assertEquals(1, relations.asked.size)
        advanceUntilIdle()
        assertEquals(2, relations.asked.size)
        assertFalse(now.opened)
    }
}
