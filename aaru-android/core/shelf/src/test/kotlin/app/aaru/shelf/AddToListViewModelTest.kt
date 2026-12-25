package app.aaru.shelf

import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.testing.MainDispatcherRule
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class AddToListViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val lists = FakeLists()
    private val dune = Listable(MediaRef(MediaType.movie, titleId = UUID(0, 1)), "Dune")
    private val dark = Listable(MediaRef(MediaType.show, titleId = UUID(0, 2)), "Dark")
    private val friday = UUID(8, 1)

    private fun TestScope.model() = AddToListViewModel(lists, lists).also { it.state.launchIn(backgroundScope) }

    @Test
    fun `a list that has it says so, and is not asked again`() = runTest(main.dispatcher) {
        lists.holds = setOf(friday)
        val model = model()
        assertNull(model.state.value.title)
        model.open(dune)
        assertEquals(setOf(friday), model.state.value.holding)
        model.add(friday)
        assertEquals(listOf("refresh"), lists.asked)
    }

    @Test
    fun `adds once, and says when it did not`() = runTest(main.dispatcher) {
        val model = model()
        model.open(dune)
        lists.gate = CompletableDeferred()
        model.add(friday)
        model.add(friday)
        assertEquals(setOf(friday), model.state.value.working)
        lists.failure = CallResult.Offline
        lists.gate.complete(Unit)
        assertEquals(listOf("refresh", "add to $friday"), lists.asked)
        assertEquals(CallResult.Offline to emptySet<UUID>(), model.state.value.run { problem to holding })
        lists.failure = null
        model.add(friday)
        assertEquals(null to setOf(friday), model.state.value.run { problem to holding })
    }

    @Test
    fun `a new list keeps its name until it is saved, and then has the title`() = runTest(main.dispatcher) {
        val model = model()
        model.open(dune)
        model.name(asks = true)
        lists.failure = CallResult.Refused("Too long.")
        model.create("Sand")
        assertEquals(NameSaving(problem = CallResult.Refused("Too long.")), model.state.value.naming)
        lists.failure = null
        model.create("Sand")
        assertNull(model.state.value.naming)
        assertEquals("add to ${bookClub.id}", lists.asked.last())
        assertEquals(setOf(bookClub.id), model.state.value.holding)
    }

    @Test
    fun `an answer for one title says nothing of the next`() = runTest(main.dispatcher) {
        val model = model()
        model.open(dune)
        lists.gate = CompletableDeferred()
        model.add(friday)
        model.open(dark)
        lists.gate.complete(Unit)
        assertEquals(AddToListState(dark), model.state.value)
        model.close()
        assertNull(model.state.value.title)
    }
}
