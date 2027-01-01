package app.aaru.feature.discover

import app.aaru.api.generated.models.ListenPage
import app.aaru.data.CallResult
import app.aaru.rules.ListenRank
import app.aaru.rules.ListenSpan
import app.aaru.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ListensViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val listens = FakeListens()
    private val model = ListensViewModel(listens)
    private val recent get() = model.state.value.recent
    private val top get() = model.state.value.top

    @Test
    fun `both lists are read when the user turns to them, and not again on the way back from a title`() =
        runTest(main.dispatcher) {
            assertTrue("nothing is asked for before", listens.asked.isEmpty())
            model.open(anew = true)
            val both = listOf("recent newest", "top Artists Month")
            assertEquals(both, listens.asked)
            assertEquals(listOf(nude, royals), recent.listens)
            assertEquals("Artists over Month", top.rows?.single()?.artist)
            assertFalse(model.state.value.loading)
            model.open(anew = false)
            assertEquals(both, listens.asked)
            model.open(anew = true)
            assertEquals(both + both, listens.asked)
        }

    @Test
    fun `a page restored after the app was closed is read although it was open before`() = runTest(main.dispatcher) {
        model.open(anew = false)
        assertEquals(listOf(nude, royals), recent.listens)
    }

    @Test
    fun `the page after begins where the last one ended, and a listen on both is there once`() =
        runTest(main.dispatcher) {
            model.refresh()
            model.more()
            assertEquals("recent ${royals.listenedAt}", listens.asked.last())
            assertEquals(listOf(nude, royals, live), recent.listens)
            assertNull(recent.next)
            listens.asked.clear()
            model.more()
            assertTrue("there is none after the last", listens.asked.isEmpty())
        }

    @Test
    fun `a page after that does not come leaves what is there, says so, and can be asked for again`() =
        runTest(main.dispatcher) {
            model.refresh()
            listens.failure = CallResult.Offline
            model.more()
            assertEquals(listOf(nude, royals), recent.listens)
            assertEquals(royals.listenedAt, recent.next)
            assertTrue(recent.noMore)
            assertFalse(recent.loadingMore)
            listens.failure = null
            model.more()
            assertEquals(listOf(nude, royals, live), recent.listens)
            assertFalse(recent.noMore)
        }

    @Test
    fun `an older page on its way when the log is read again never lands under the new one`() =
        runTest(main.dispatcher) {
            model.refresh()
            val slow = CompletableDeferred<Unit>()
            listens.gate = slow
            model.more()
            assertTrue(recent.loadingMore)
            model.more()
            assertEquals("it is asked for once", 1, listens.asked.count { it == "recent ${royals.listenedAt}" })
            listens.gate = CompletableDeferred(Unit)
            listens.pages = { ListenPage(listOf(arcade)) }
            model.refresh()
            slow.complete(Unit)
            assertEquals(listOf(arcade), recent.listens)
            assertFalse(recent.loadingMore)
        }

    @Test
    fun `a first read that fails has no list, and a later one keeps what is there`() = runTest(main.dispatcher) {
        listens.failure = CallResult.Offline
        model.refresh()
        assertNull(recent.listens)
        assertNull(top.rows)
        assertEquals(CallResult.Offline to CallResult.Offline, recent.problem to top.problem)
        listens.failure = null
        model.read()
        model.rank()
        assertEquals(null to null, recent.problem to top.problem)
        listens.failure = CallResult.Offline
        model.refresh()
        assertEquals(listOf(nude, royals), recent.listens)
        assertEquals(1, top.rows?.size)
        assertEquals(CallResult.Offline to CallResult.Offline, recent.problem to top.problem)
    }

    @Test
    fun `another ranking clears the rows, and a slow answer to the one before is dropped`() = runTest(main.dispatcher) {
        model.refresh()
        val slow = CompletableDeferred<Unit>()
        listens.gate = slow
        model.choose(rank = ListenRank.Tracks)
        assertNull(top.rows)
        assertTrue(top.loading)
        listens.gate = CompletableDeferred(Unit)
        model.choose(span = ListenSpan.Year)
        slow.complete(Unit)
        assertEquals("Tracks over Year", top.rows?.single()?.artist)
        listens.asked.clear()
        model.choose(ListenRank.Tracks, ListenSpan.Year)
        assertTrue("what is chosen already is not read again", listens.asked.isEmpty())
    }
}
