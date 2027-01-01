package app.aaru.feature.title

import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryItemPatch.Clear
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TitleDetail
import app.aaru.data.CallResult
import app.aaru.data.library.Shelf
import app.aaru.data.title.TitleWrite
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TitleViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private inner class Page(
        test: TestScope,
        entry: LibraryEntry = severance,
        title: TitleDetail = severanceTitle,
        onShelf: Boolean = true
    ) {
        val shelf = MutableStateFlow(Shelf(listOf(entry.stripped()).filter { onShelf }, synced = onShelf))
        val pages = FakePages(entry, CallResult.Done(title), shelf)
        val library = FakeLibrary(shelf)
        val model = TitleViewModel(entry.id, pages, library, test.backgroundScope)
        val room get() = model.content.value as TitleContent.Room

        init {
            model.content.launchIn(test.backgroundScope)
        }

        fun opened() = apply { model.refresh("US") }
    }

    private fun LibraryEntry.stripped() = copy(watchedEpisodes = null, runs = null)

    private fun episode(number: Int) = EpisodeRef(1, number)

    @Test
    fun `shows the shelf's item at once, and nothing to tick until the ticks are known`() = runTest(main.dispatcher) {
        val page = Page(this)
        page.pages.readGate = CompletableDeferred()
        page.opened()
        assertEquals("Severance", page.room.entry.title.title)
        assertNull(page.room.seasons)
        page.pages.readGate.complete(Unit)
        assertEquals("specials last", listOf(1, 2, 0), page.room.seasons?.map { it.number })
        assertEquals(setOf(episode(1), episode(2), episode(3)), page.room.watched)
        assertEquals("US", page.room.places?.region)
    }

    @Test
    fun `a tick shows before it is saved, another goes on beside it, and the same twice is one`() =
        runTest(main.dispatcher) {
            val page = Page(this).opened()
            val fourth = TitleWrite.Tick(episode(4), true)
            page.pages.gates[fourth] = CompletableDeferred()
            page.model.tick(episode(4))
            page.model.tick(episode(4))
            page.model.tick(episode(5))
            assertEquals(5, page.room.watched.size)
            assertEquals(5, page.room.entry.progress?.watchedCount)
            assertTrue(page.room.isTicking(episode(4)))
            assertFalse(page.room.isTicking(episode(5)))
            page.pages.gates.getValue(fourth).complete(Unit)
            assertEquals(listOf(fourth, TitleWrite.Tick(episode(5), true)), page.pages.writes)
            assertEquals(5, page.room.watched.size)
            assertFalse(page.room.isTicking(episode(4)))
        }

    @Test
    fun `what the server refuses goes back, and says why`() = runTest(main.dispatcher) {
        val page = Page(this).opened()
        page.model.told.test {
            page.pages.refusal = CallResult.Refused("Not now.")
            page.model.tick(episode(1))
            assertEquals(Told.Failed(CallResult.Refused("Not now.")), awaitItem())
            assertTrue(episode(1) in page.room.watched)
            page.pages.refusal = CallResult.Offline
            page.model.rate(BigDecimal(3))
            advanceTimeBy(1_000)
            assertEquals(Told.Failed(CallResult.Offline), awaitItem())
            assertEquals(BigDecimal("8.5"), page.room.entry.rating)
        }
    }

    @Test
    fun `an answer that was asked for before a tick does not take the tick off`() = runTest(main.dispatcher) {
        val page = Page(this).opened()
        page.pages.readGate = CompletableDeferred()
        page.model.refresh("US")
        page.model.tick(episode(4))
        page.pages.readGate.complete(Unit)
        assertTrue(episode(4) in page.room.watched)
    }

    @Test
    fun `a change made elsewhere brings its ticks in, and this page's own asks for nothing`() =
        runTest(main.dispatcher) {
            val page = Page(this).opened()
            val reads = page.pages.reads
            page.model.tick(episode(4))
            page.model.mark(season = 1)
            assertEquals(reads, page.pages.reads)
            val later = severance.copy(
                updatedAt = severance.updatedAt.plusHours(1),
                watchedEpisodes = listOf(episode(1))
            )
            page.pages.saved = later
            page.shelf.value = Shelf(listOf(later.stripped()), synced = true)
            assertEquals(setOf(episode(1)), page.room.watched)
        }

    @Test
    fun `ticks go to the open rewatch, or to the first watch while that is on screen`() = runTest(main.dispatcher) {
        val page = Page(this, dark, darkTitle).opened()
        val run = dark.activeRun?.id
        assertEquals(setOf(episode(1)), page.room.watched)
        assertEquals(episode(2), page.room.next)
        page.model.tick(episode(2))
        assertEquals(setOf(episode(1), episode(2)), page.room.watched)
        assertEquals("the first watch is untouched", 6, page.room.entry.watchedEpisodes?.size)
        page.model.showFirst(true)
        assertEquals(6, page.room.watched.size)
        page.model.tick(episode(3))
        val expected = listOf(TitleWrite.Tick(episode(2), true, run), TitleWrite.Tick(episode(3), false))
        assertEquals(expected, page.pages.writes)

        page.pages.answer = { entry, _ -> entry.copy(activeRun = null) }
        page.model.send(TitleWrite.DeleteRun(checkNotNull(run)))
        assertFalse("no rewatch, no switch", page.room.showsFirst)
    }

    @Test
    fun `Watched on a show ticks what has aired, and shows what the server made of it`() = runTest(main.dispatcher) {
        val page = Page(this).opened()
        page.pages.answer = { entry, _ -> entry.copy(status = LibraryStatus.inProgress) }
        page.model.choose(LibraryStatus.inProgress)
        page.model.choose(LibraryStatus.finished)
        page.model.choose(LibraryStatus.onHold)
        val expected = listOf(TitleWrite.Show(), TitleWrite.Item(LibraryItemPatch(status = LibraryStatus.onHold)))
        assertEquals("the status it has is not sent", expected, page.pages.writes)
        assertEquals(LibraryStatus.inProgress, page.room.entry.status)
    }

    @Test
    fun `a run of changes to the rating is one action, a 0 is a rating, and the same again is none`() =
        runTest(main.dispatcher) {
            val page = Page(this).opened()
            listOf("9", "9.5", "0").forEach {
                page.model.rate(BigDecimal(it))
                assertEquals("shown at once", BigDecimal(it), page.room.entry.rating)
                advanceTimeBy(100)
            }
            assertTrue(page.pages.writes.isEmpty())
            advanceTimeBy(500)
            runCurrent()
            val zero = TitleWrite.Item(LibraryItemPatch(rating = BigDecimal(0)))
            assertEquals(listOf<TitleWrite>(zero), page.pages.writes)
            page.model.rate(BigDecimal(0))
            advanceTimeBy(1_000)
            assertEquals(1, page.pages.writes.size)

            page.model.rate(BigDecimal(4))
            page.model.rate(null)
            page.model.rate(null)
            advanceTimeBy(1_000)
            val cleared = TitleWrite.Item(LibraryItemPatch(clear = listOf(Clear.rating)))
            assertEquals("the 4 never left", listOf<TitleWrite>(zero, cleared), page.pages.writes)
            assertNull(page.room.entry.rating)
        }

    @Test
    fun `an emptied note is cleared`() = runTest(main.dispatcher) {
        val page = Page(this).opened()
        page.model.note(" Better the second time. ")
        page.model.note("  ")
        val expected = listOf<TitleWrite>(
            TitleWrite.Item(LibraryItemPatch(notes = "Better the second time.")),
            TitleWrite.Item(LibraryItemPatch(clear = listOf(Clear.notes)))
        )
        assertEquals(expected, page.pages.writes)
        assertNull(page.room.entry.notes)
    }

    @Test
    fun `undo reads the item again`() = runTest(main.dispatcher) {
        val page = Page(this).opened()
        page.library.onUndo = { page.pages.saved = severance.copy(updatedAt = severance.updatedAt.plusSeconds(1)) }
        page.model.told.test {
            page.model.tick(episode(4))
            page.model.undo(checkNotNull(awaitItem().undo))
            assertEquals(Told.Undone, awaitItem())
            assertEquals(3, page.room.watched.size)
        }
    }

    @Test
    fun `offline shows what the shelf has, and only an item the server lacks is missing`() = runTest(main.dispatcher) {
        val page = Page(this)
        page.pages.readFailure = CallResult.Offline
        page.pages.detail = CallResult.Offline
        page.opened()
        assertEquals(CallResult.Offline, page.room.behind)
        assertEquals(CallResult.Offline, page.room.failed)

        page.pages.readFailure = CallResult.Refused("Not found.")
        page.shelf.value = Shelf(synced = true)
        page.model.refresh("US")
        assertEquals(TitleContent.Gone, page.model.content.value)
    }

    @Test
    fun `opens after the app was closed, before the shelf is back`() = runTest(main.dispatcher) {
        val page = Page(this, onShelf = false)
        assertEquals(TitleContent.Loading, page.model.content.value)
        page.opened()
        assertEquals(3, page.room.seasons?.size)
    }

    @Test
    fun `removing names what is gone, and a refusal leaves the page`() = runTest(main.dispatcher) {
        val page = Page(this).opened()
        page.model.told.test {
            page.library.failure = CallResult.Offline
            page.model.remove()
            assertEquals(Told.Failed(CallResult.Offline), awaitItem())
            page.library.failure = null
            page.model.remove()
            assertEquals(Told.Removed("Severance"), awaitItem())
        }
    }

    @Test
    fun `only the tap that finished the title says so`() = runTest(main.dispatcher) {
        val page = Page(this, arrival.copy(status = LibraryStatus.inProgress), detail(arrival, "")).opened()
        val watched = TitleWrite.Item(LibraryItemPatch(status = LibraryStatus.finished))
        page.pages.gates[watched] = CompletableDeferred()
        page.model.told.test {
            page.model.note("Again")
            assertFalse((awaitItem() as Told.Wrote).finished)
            page.model.choose(LibraryStatus.finished)
            page.pages.gates.getValue(watched).complete(Unit)
            assertTrue((awaitItem() as Told.Wrote).finished)
            page.model.note("Once more")
            assertFalse("it was finished already", (awaitItem() as Told.Wrote).finished)
        }
    }
}
