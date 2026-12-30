package app.aaru.feature.library

import androidx.lifecycle.SavedStateHandle
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import app.aaru.rules.NowItem
import app.aaru.rules.NowSort
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LibraryViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private fun content(shelf: Shelf, filter: LibraryFilter = LibraryFilter()) =
        libraryState(shelf, filter, rows = false, pending = emptySet()).content

    private fun LibraryContent.names() = (this as LibraryContent.Titles).titles.map { it.entry.title.title }

    @Test
    fun `a failure never reads as an empty library, and neither does a sync on its way`() {
        assertEquals(LibraryContent.Loading, content(Shelf()))
        assertEquals(LibraryContent.Loading, content(Shelf(syncing = true, problem = CallResult.Offline)))
        assertEquals(LibraryContent.Failed(CallResult.Offline), content(Shelf(problem = CallResult.Offline)))
        assertEquals(LibraryContent.Empty, content(Shelf(synced = true)))
        val cached = libraryState(Shelf(everything, problem = CallResult.Offline), LibraryFilter(), false, emptySet())
        assertEquals("the cached shelf shows, with why it may be old", CallResult.Offline, cached.behind)
        assertEquals(everything.size, cached.content.names().size)
    }

    @Test
    fun `counts the chosen kind in each status`() {
        val shows = libraryState(Shelf(everything), LibraryFilter(MediaKind.Show), false, emptySet())
        assertEquals(mapOf(LibraryStatus.inProgress to 1, LibraryStatus.finished to 1), shows.counts)
        assertEquals(listOf("Severance", "Dark"), shows.content.names())
    }

    @Test
    fun `now leads, until another status or a word leads instead`() {
        fun now(filter: LibraryFilter) =
            (content(Shelf(everything), filter) as LibraryContent.Titles).now.map { it.group }
        assertEquals(listOf(NowGroup.Watching, NowGroup.Reading), now(LibraryFilter()))
        assertEquals(listOf(NowGroup.Reading), now(LibraryFilter(MediaKind.Book, LibraryStatus.inProgress)))
        assertTrue(now(LibraryFilter(status = LibraryStatus.finished)).isEmpty())
        assertTrue(now(LibraryFilter(words = "du")).isEmpty())
    }

    @Test
    fun `words find a title by its maker too, inside the chosen kind and status`() {
        val shelf = Shelf(everything)
        assertEquals(listOf("In Rainbows"), content(shelf, LibraryFilter(words = "radioh")).names())
        assertEquals(LibraryContent.NothingMatches, content(shelf, LibraryFilter(MediaKind.Film, words = "radioh")))
        assertEquals(LibraryContent.NothingMatches, content(shelf, LibraryFilter(status = LibraryStatus.dropped)))
    }

    private val lists = FakeLists(friday, bookClub)

    private fun model(library: FakeLibrary, saved: SavedStateHandle = SavedStateHandle()) =
        LibraryViewModel(library, lists, FakeDisplay(), LibraryActions(library), saved, Dispatchers.Main)

    @Test
    fun `the kind, the status and the layout are kept`() = runTest(main.dispatcher) {
        val saved = SavedStateHandle()
        val model = model(FakeLibrary(Shelf(everything)), saved)
        model.state.launchIn(backgroundScope)
        model.choose(MediaKind.Show)
        model.choose(LibraryStatus.finished)
        model.showRows(true)
        assertTrue(model.state.value.showsRows)
        assertEquals(listOf("Dark"), model.state.value.content.names())
        val again = model(FakeLibrary(), saved).state.value.filter
        assertEquals(LibraryFilter(MediaKind.Show, LibraryStatus.finished), again)
    }

    @Test
    fun `it counts the lists, and reads them with the library`() = runTest(main.dispatcher) {
        val library = FakeLibrary(Shelf(everything))
        val model = model(library)
        model.state.launchIn(backgroundScope)
        model.refresh()
        assertEquals(2, model.state.value.lists)
        assertEquals(listOf("sync") to 1, library.asked to lists.reads)
    }

    @Test
    fun `opened on a status, of one kind or of all, it shows all of that, whatever was chosen before`() =
        runTest(main.dispatcher) {
            val model = model(FakeLibrary(Shelf(everything)))
            model.state.launchIn(backgroundScope)
            model.choose(MediaKind.Book)
            model.type("du")
            model.open(LibraryView(LibraryStatus.finished))
            assertEquals(LibraryFilter(status = LibraryStatus.finished), model.state.value.filter)
            assertEquals(listOf("Dark", "In Rainbows"), model.state.value.content.names())
            model.open(LibraryView(LibraryStatus.finished, MediaKind.Music))
            assertEquals("a kind's page asks for its own", listOf("In Rainbows"), model.state.value.content.names())
        }

    @Test
    fun `one write at a time for a title, and it says what came of it`() = runTest(main.dispatcher) {
        val library = FakeLibrary(Shelf(everything)).apply { gate = CompletableDeferred() }
        val model = model(library)
        model.state.launchIn(backgroundScope)
        val item = NowItem(berserk, MediaKind.Manga)
        model.said.test {
            model.step(item, NowWrite.Chapter(113))
            model.step(item, NowWrite.Chapter(113))
            assertEquals(setOf(berserk.id), model.state.value.pending)
            library.gate.complete(Unit)
            assertEquals(Said.Stepped(item, NowWrite.Chapter(113), library.action), awaitItem())
            assertEquals("the second tap sent nothing", 1, library.asked.size)
            assertTrue(model.state.value.pending.isEmpty())

            model.undo(library.action)
            assertEquals(Said.Undone, awaitItem())
            library.failure = CallResult.Offline
            model.remove(arrival)
            val failed = awaitItem()
            assertEquals(Said.Failed(CallResult.Offline), failed)
            assertNull("nothing to take back", failed.undo)
        }
    }

    @Test
    fun `a group's page loads what airs, and again after a tick`() = runTest(main.dispatcher) {
        val library = FakeLibrary(Shelf(everything))
        val model = NowGroupViewModel(library, FakeDisplay(), LibraryActions(library), Dispatchers.Main)
        model.state.launchIn(backgroundScope)
        model.refresh(NowGroup.Reading)
        assertEquals("a book airs nowhere", listOf("sync"), library.asked)
        model.refresh(NowGroup.Watching)
        assertEquals(severanceFacts, model.state.value.facts[severance.id])
        model.step(NowItem(severance, MediaKind.Show), NowWrite.Finish, NowGroup.Watching)
        assertEquals(2, library.asked.count { it == "watching" })
    }

    @Test
    fun `the backlog is A to Z unless another order is chosen`() {
        fun backlog(name: String) = frieren.copy(id = UUID.randomUUID(), title = frieren.title.copy(title = name))
        val state = NowGroupState(listOf(backlog("Monster"), severance, backlog("Akira")))
        val recent = state.titles(NowGroup.Watching, null, NowSort.Recent)
        assertEquals(listOf("Akira", "Monster"), recent.backlog.map { it.entry.title.title })
        assertEquals(listOf("Severance"), recent.active.map { it.entry.title.title })
        assertTrue(state.titles(NowGroup.Listening, null, NowSort.Recent).active.isEmpty())
    }
}
