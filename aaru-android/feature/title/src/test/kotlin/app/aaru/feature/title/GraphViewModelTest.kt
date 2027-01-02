package app.aaru.feature.title

import app.aaru.api.generated.models.RelationOrder
import app.aaru.data.CallResult
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.util.UUID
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
class GraphViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val relations = FakeRelations()
    private val prophecy = duneGraph.nodes[3]

    private fun model(of: GraphOf = GraphOf.Title(duneTitle)) = GraphViewModel(of, relations)
    private val GraphViewModel.now get() = state.value
    private fun gate(question: String) = CompletableDeferred<Unit>().also { relations.gates[question] = it }

    @Test
    fun `a graph that is not all there is asked for once more, and no more than that`() = runTest(main.dispatcher) {
        relations.answer = CallResult.Done(duneGraph.copy(partial = true))
        val model = model()
        model.refresh()
        assertTrue("what there is shows meanwhile", model.now.graph?.partial == true)
        advanceTimeBy(4_900)
        assertEquals(1, relations.asked.size)
        advanceUntilIdle()
        assertEquals(List(2) { "title 5 release" }, relations.asked)
    }

    @Test
    fun `an answer to an older question is not shown`() = runTest(main.dispatcher) {
        val release = gate("title 5 release")
        val model = model()
        model.refresh()
        model.order(RelationOrder.story)
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(RelationOrder.story, model.now.graph?.order)
        assertFalse(model.now.loading)
        model.order(RelationOrder.story)
        assertEquals("the same order is not asked for again", 2, relations.asked.size)
    }

    @Test
    fun `a read that fails leaves the graph there was, and its order`() = runTest(main.dispatcher) {
        val model = model()
        relations.answer = CallResult.Offline
        model.refresh()
        assertNull(model.now.graph)
        assertEquals(CallResult.Offline, model.now.problem)
        relations.answer = CallResult.Done(duneGraph)
        model.refresh()
        assertNull(model.now.problem)
        relations.answer = CallResult.Offline
        model.order(RelationOrder.story)
        assertEquals(duneGraph, model.now.graph)
        assertEquals(RelationOrder.release, model.now.asked.order)
        assertEquals(CallResult.Offline, model.now.problem)
    }

    @Test
    fun `the graph is walked out from another title, and says when it cannot be`() = runTest(main.dispatcher) {
        val model = model()
        model.refresh()
        model.order(RelationOrder.story)
        model.centre(prophecy)
        assertEquals(listOf("find Dune: Prophecy", "title 6 release"), relations.asked.takeLast(2))
        assertEquals(Asked(GraphOf.Title(UUID(0, 6))), model.now.asked)
        relations.found = CallResult.Refused(null)
        model.news.test {
            model.centre(prophecy)
            assertEquals(GraphNews.NotCentred("Dune: Prophecy", CallResult.Refused(null)), awaitItem())
        }
        assertEquals("the graph stays where it was", Asked(GraphOf.Title(UUID(0, 6))), model.now.asked)
    }

    @Test
    fun `a title still being looked for does not move a graph that was asked for since`() = runTest(main.dispatcher) {
        val finding = gate("find Dune: Prophecy")
        val model = model()
        model.refresh()
        model.centre(prophecy)
        model.order(RelationOrder.story)
        finding.complete(Unit)
        runCurrent()
        assertEquals(Asked(GraphOf.Title(duneTitle), RelationOrder.story), model.now.asked)
    }

    @Test
    fun `the chain is planned once, in the order on screen`() = runTest(main.dispatcher) {
        val planning = gate("chain 5 story")
        val model = model()
        model.planChain()
        assertTrue("there is no chain yet", relations.asked.isEmpty())
        model.refresh()
        model.order(RelationOrder.story)
        model.news.test {
            model.planChain()
            model.planChain()
            assertTrue(model.planning.value)
            planning.complete(Unit)
            assertEquals(GraphNews.Planned(UUID(0, 7)), awaitItem())
            assertFalse(model.planning.value)
            assertEquals(1, relations.asked.count { it.startsWith("chain") })
            relations.planned = CallResult.Refused("That is all for today.")
            model.planChain()
            assertEquals(GraphNews.NotPlanned(CallResult.Refused("That is all for today.")), awaitItem())
        }
    }

    @Test
    fun `a list is drawn in its own order, and has no chain to add`() = runTest(main.dispatcher) {
        val model = model(GraphOf.List(UUID(0, 8)))
        model.refresh()
        model.planChain()
        assertEquals(listOf("list 8"), relations.asked)
        assertEquals(duneGraph, model.now.graph)
    }

    @Test
    fun `a title's page reads its relations again each time it is come back to`() = runTest(main.dispatcher) {
        val model = RelatedViewModel(duneTitle, relations)
        assertNull("nothing is said while they are on their way", model.state.value.related())
        model.refresh()
        val related = model.state.value.related() as Related.Titles
        assertEquals("Dune: Part Two", related.startsAt)
        assertEquals("what Aaru is asked about", "Dune: Part One" to duneTitle, related.name to related.id)
        relations.answer = CallResult.Done(duneGraph.copy(startHere = "Dune: Part Three"))
        model.refresh()
        assertEquals("Dune: Part Three", (model.state.value.related() as Related.Titles).startsAt)
    }

    @Test
    fun `a title related to nothing says nothing, and one whose relations did not load says so`() {
        val asked = Asked(GraphOf.Title(duneTitle))
        assertNull(GraphState(asked, duneGraph.copy(edges = emptyList()), loading = false).related())
        assertEquals(
            Related.Failed(loading = true),
            GraphState(asked, loading = true, problem = CallResult.Offline).related()
        )
    }
}
