package app.aaru.feature.search

import androidx.lifecycle.SavedStateHandle
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListItem
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.SearchResults
import app.aaru.api.generated.models.TitleSummary
import app.aaru.data.CallResult
import app.aaru.data.catalog.CatalogSearch
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class Catalog : CatalogSearch {
        val asked = mutableListOf<String>()
        var answer: CallResult<SearchResults> = CallResult.Done(SearchResults(listOf(dune, prophecy), false))

        override suspend fun search(text: String, kind: MediaKind?): CallResult<SearchResults> {
            asked += "$text $kind"
            return answer
        }
    }

    private class Shelved : Library {
        override val shelf = MutableStateFlow(Shelf())
        val added = mutableListOf<LibraryStatus>()
        var answer = CompletableDeferred<CallResult<LibraryEntry>>()

        override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> {
            added += status
            return answer.await()
        }

        override suspend fun sync() = error("not from search")
        override suspend fun write(item: NowItem, step: NowWrite) = error("not from search")
        override suspend fun markWatched(entry: LibraryEntry) = error("not from search")
        override suspend fun remove(id: UUID) = error("not from search")
        override suspend fun undo(action: UUID) = error("not from search")
        override suspend fun watching() = error("not from search")
    }

    private val catalog = Catalog()
    private val library = Shelved()
    private val saved = SavedStateHandle()

    private val lists = FakeLists()

    private val plans = FakePlans()

    private fun TestScope.model(purpose: SearchPurpose = SearchPurpose.Library) =
        SearchViewModel(purpose, catalog, Destinations(library, lists, plans), saved, Dispatchers.Main)
            .also { it.state.launchIn(backgroundScope) }

    @Test
    fun `opened from a list it adds to that, and not to the library`() = runTest(main.dispatcher) {
        val model = model(SearchPurpose.List(bookClub.id))
        assertEquals("nothing had read it", listOf("read"), lists.asked)
        assertEquals(Into(null), model.state.value.into)
        lists.detail.value = bookClub
        model.type("dune")
        advanceTimeBy(301)
        assertEquals(Into("Book club"), model.state.value.into)
        assertFalse(model.state.value.hits.first().onList)
        model.added.test {
            val hit = model.state.value.hits.first()
            model.addToList(hit)
            assertEquals(Added(hit, list = Into("Book club")), awaitItem())
            assertEquals("add to ${bookClub.id}", lists.asked.last())
            assertEquals(emptyList<LibraryStatus>(), library.added)
            val item = ListItem(entry(dune).title)
            lists.detail.value = bookClub.copy(items = listOf(item), titles = listOf(item.title))
            runCurrent()
            assertEquals(listOf(true, false), model.state.value.hits.map { it.onList })
        }
    }

    @Test
    fun `for an import's row it asks for what the row says, and a result is what it means`() =
        runTest(main.dispatcher) {
            val row = SearchPurpose.Import(UUID(0, 9), 3, "Dune", 2024, MediaKind.Show)
            val model = model(row)
            assertEquals(row, model.state.value.row)
            model.type("Dune")
            advanceTimeBy(301)
            assertEquals("dune Show".lowercase(), catalog.asked.last().lowercase())
            val hits = model.state.value.hits
            assertEquals("that year first", listOf("Dune: Prophecy", "Dune"), hits.map { it.title.title })
            model.added.test {
                model.match(hits.first())
                assertEquals(Added(hits.first(), matched = true), awaitItem())
                assertEquals(listOf("${UUID(0, 9)} 3 Dune: Prophecy"), plans.matched)
                plans.answer = CallResult.Refused("Not now.")
                model.match(hits.last())
                assertEquals(CallResult.Refused("Not now."), awaitItem().failure)
            }
            model.choose(null)
            assertEquals("all kinds are a choice too", null, model(row).state.value.query.kind)
        }

    private fun entry(hit: CatalogHit): LibraryEntry {
        val now = OffsetDateTime.parse("2026-12-24T09:00:00Z")
        val title = TitleSummary(UUID(0, 1), hit.type, hit.title, false, hit.ids)
        return LibraryEntry(UUID(0, 2), title, LibraryStatus.wishlist, false, now, now, false)
    }

    @Test
    fun `asks once typing stops, for two letters or more`() = runTest(main.dispatcher) {
        val model = model()
        model.type("d")
        advanceTimeBy(1_000)
        assertFalse(model.state.value.searching)
        model.type("du")
        advanceTimeBy(200)
        model.type("dune ")
        assertTrue(model.state.value.searching)
        advanceTimeBy(299)
        assertEquals(emptyList<String>(), catalog.asked)
        advanceTimeBy(2)
        assertEquals(listOf("dune null"), catalog.asked)
        assertEquals(listOf("Dune", "Dune: Prophecy"), model.state.value.hits.map { it.title.title })
        assertFalse(model.state.value.searching)
    }

    @Test
    fun `the last results stay until the next, and none is only said once it is known`() = runTest(main.dispatcher) {
        val model = model()
        model.type("dune")
        advanceTimeBy(301)
        catalog.answer = CallResult.Done(SearchResults(emptyList(), true, "AniList is down."))
        model.choose(MediaKind.Book)
        assertEquals(2, model.state.value.hits.size)
        assertFalse(model.state.value.nothingFound)
        advanceTimeBy(301)
        assertTrue(model.state.value.nothingFound)
        assertEquals("AniList is down.", model.state.value.notice)
        assertEquals("dune Book", catalog.asked.last())
        assertEquals("the kind outlives the app", MediaKind.Book, model().state.value.query.kind)
    }

    @Test
    fun `a failure is not nothing found`() = runTest(main.dispatcher) {
        catalog.answer = CallResult.Offline
        val model = model()
        model.type("dune")
        advanceTimeBy(301)
        assertEquals(CallResult.Offline, model.state.value.problem)
        assertFalse(model.state.value.nothingFound)
        catalog.answer = CallResult.Done(SearchResults(listOf(dune), false))
        model.retry()
        advanceTimeBy(301)
        assertEquals(1, model.state.value.hits.size)
        model.type("")
        runCurrent()
        assertEquals(emptyList<Hit>(), model.state.value.hits)
        assertFalse(model.state.value.searching)
    }

    @Test
    fun `adds once, and shows it as the library's when it is`() = runTest(main.dispatcher) {
        val model = model()
        model.type("dune")
        advanceTimeBy(301)
        val hit = model.state.value.hits.first()
        model.added.test {
            model.add(hit, LibraryStatus.inProgress)
            model.add(hit, LibraryStatus.wishlist)
            assertTrue(model.state.value.hits.first().adding)
            library.shelf.value = Shelf(listOf(entry(dune)))
            library.answer.complete(CallResult.Done(entry(dune)))
            assertEquals(Added(hit, LibraryStatus.inProgress), awaitItem())
            assertEquals(listOf(LibraryStatus.inProgress), library.added)
            runCurrent()
            assertEquals(listOf(true, false), model.state.value.hits.map { it.item != null })

            library.answer = CompletableDeferred(CallResult.Refused("Not now."))
            model.add(model.state.value.hits.last(), LibraryStatus.wishlist)
            assertEquals(CallResult.Refused("Not now."), awaitItem().failure)
        }
    }

    @Test
    fun `leaves out a type added later, and the same title twice`() = runTest(main.dispatcher) {
        val later = catalogHit("Dune", MediaType.unknown, "7", 2030)
        catalog.answer = CallResult.Done(SearchResults(listOf(later, dune, dune), false))
        val model = model()
        model.type("dune")
        advanceTimeBy(301)
        assertEquals(1, model.state.value.hits.size)
    }
}
