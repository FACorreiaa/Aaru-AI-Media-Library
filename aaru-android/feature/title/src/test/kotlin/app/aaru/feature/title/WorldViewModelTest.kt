package app.aaru.feature.title

import app.aaru.data.CallResult
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorldViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val built = CallResult.Done(duneWorld)
    private val building = CallResult.Done(mappingWorld)

    private fun model(worlds: FakeWorlds) = WorldViewModel(duneTitle, worlds)
    private val WorldViewModel.now get() = state.value

    @Test
    fun `a World that is being built is asked for again until it is there`() = runTest(main.dispatcher) {
        val worlds = FakeWorlds(building, building, built)
        val model = model(worlds)
        model.refresh()
        assertNull("there is no map yet", model.now.ready)
        assertTrue(model.now.loading)
        advanceTimeBy(3_900)
        assertEquals(1, worlds.asked.size)
        advanceUntilIdle()
        assertEquals(duneWorld, model.now.ready)
        assertFalse(model.now.loading)
        assertEquals(List(3) { "world 5" }, worlds.asked)
    }

    @Test
    fun `it is left after six tries, and coming back to the page starts over without a second asker`() =
        runTest(main.dispatcher) {
            val worlds = FakeWorlds(building)
            val model = model(worlds)
            model.refresh()
            advanceUntilIdle()
            assertEquals(6, worlds.asked.size)
            assertFalse(model.now.loading)
            assertNull(model.now.ready)
            model.refresh()
            advanceTimeBy(1_000)
            model.refresh()
            advanceUntilIdle()
            assertEquals("one more from the read that was ended", 6 + 1 + 6, worlds.asked.size)
        }

    @Test
    fun `a read that fails leaves the map there was`() = runTest(main.dispatcher) {
        val worlds = FakeWorlds(CallResult.Offline)
        val model = model(worlds)
        model.refresh()
        assertEquals(CallResult.Offline, model.now.problem)
        assertEquals("a failure is not asked again by itself", 1, worlds.asked.size)
        worlds.answers[0] = built
        model.refresh()
        assertNull(model.now.problem)
        worlds.answers[0] = CallResult.Offline
        model.refresh()
        assertEquals(duneWorld, model.now.ready)
        assertEquals(CallResult.Offline, model.now.problem)
    }

    @Test
    fun `the rest is planned once however often it is tapped, and a refusal is passed on`() = runTest(main.dispatcher) {
        val worlds = FakeWorlds(built)
        val gate = CompletableDeferred<Unit>().also { worlds.gate = it }
        val model = model(worlds)
        model.planned.test {
            model.planRest()
            model.planRest()
            assertTrue(model.now.planning)
            gate.complete(Unit)
            assertEquals(CallResult.Done(UUID(0, 7)), awaitItem())
            assertFalse(model.now.planning)
            assertEquals(listOf("rest 5"), worlds.asked)
            worlds.planned = CallResult.Refused("That is all for today.")
            model.planRest()
            assertEquals(CallResult.Refused("That is all for today."), awaitItem())
        }
    }

    @Test
    fun `the user's Worlds stay when a later read fails`() = runTest(main.dispatcher) {
        val worlds = FakeWorlds(built)
        val model = WorldsViewModel(worlds)
        worlds.mine = CallResult.Offline
        model.refresh()
        assertEquals(WorldsPage(loading = false, problem = CallResult.Offline), model.state.value)
        worlds.mine = CallResult.Done(myWorlds)
        model.refresh()
        assertEquals(WorldsPage(myWorlds, loading = false), model.state.value)
        worlds.mine = CallResult.Offline
        model.refresh()
        assertEquals(WorldsPage(myWorlds, loading = false, problem = CallResult.Offline), model.state.value)
    }
}
