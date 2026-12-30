package app.aaru.feature.discover

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.library.Shelf
import app.aaru.rules.MediaKind
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class KindViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val discover = FakeDiscover().apply { sent = kindRows }
    private val library = FakeLibrary().apply { shelf.value = Shelf(books + rainbows, synced = true) }
    private val year = FakeYear()
    private var imports = FakeImports(waits(1), waits(2))
    private val clock = Clock.fixed(Instant.parse("2026-12-30T15:00:00Z"), zone)

    private fun model(kind: MediaKind) = KindViewModel(
        kind,
        RowsReader(discover),
        BooksReader(year, imports),
        Shelved(library, LibraryActions(library), clock),
        main.dispatcher
    )

    @Test
    fun `books have their shelf, this year's figures, what waits and the kind's rows`() = runTest(main.dispatcher) {
        val model = model(MediaKind.Book)
        model.state.launchIn(backgroundScope)
        backgroundScope.launch { model.follow() }
        val state = model.state.first { it.books?.read == 7 }
        assertEquals(listOf(piranesi), state.shelves.first().first)
        assertEquals(1 to 2, state.books?.run { reading to planned })
        assertEquals("newest first", listOf(waits(2), waits(1)), state.books?.waiting)
        assertEquals(listOf("books_trending", "books_classics"), state.rows.rows?.map { it.id })
        assertFalse(state.holdsNothing)
        assertEquals(listOf("rows") to 1, discover.asked to imports.reads)
    }

    @Test
    fun `the year is counted again when the library changes, and keeps its figure when that fails`() =
        runTest(main.dispatcher) {
            val model = model(MediaKind.Book)
            model.state.launchIn(backgroundScope)
            backgroundScope.launch { model.follow() }
            assertEquals(1, year.asked)
            year.answer = CallResult.Offline
            library.shelf.update { it.copy(changes = it.changes + 1) }
            assertEquals(2 to 7, year.asked to model.state.value.books?.read)
        }

    @Test
    fun `an album's page asks for nothing about books`() = runTest(main.dispatcher) {
        val model = model(MediaKind.Music)
        model.state.launchIn(backgroundScope)
        backgroundScope.launch { model.follow() }
        model.refresh()
        val state = model.state.value
        assertNull(state.books)
        assertEquals(listOf("music_new"), state.rows.rows?.map { it.id })
        assertEquals(0 to 0, year.asked to imports.reads)
        assertEquals(listOf("rows", "rows"), discover.asked)
    }

    @Test
    fun `an empty shelf is only said to be empty once the library is known`() {
        fun state(shelf: Shelf) = kindState(MediaKind.Book, shelf)
        val unknown = state(Shelf())
        assertEquals(false to false, unknown.holdsNothing to unknown.books?.none)
        val before = state(Shelf(listOf(rainbows)))
        assertEquals("the import box waits for the sync", true to false, before.holdsNothing to before.books?.none)
        val synced = state(Shelf(listOf(rainbows), synced = true))
        assertEquals(true to true, synced.holdsNothing to synced.books?.none)
        val dropped = state(Shelf(listOf(emma.copy(status = LibraryStatus.dropped)), synced = true))
        assertEquals("one that was dropped is a book", true to false, dropped.holdsNothing to dropped.books?.none)
        assertNull(kindState(MediaKind.Manga, Shelf(synced = true)).books)
    }

    @Test
    fun `a title is added from its row, and says so`() = runTest(main.dispatcher) {
        val model = model(MediaKind.Book)
        model.said.test {
            model.add(CatalogCard(hailMary, MediaKind.Book, null, adding = false), LibraryStatus.wishlist)
            assertEquals(Said.Added(hailMary.title, MediaKind.Book, LibraryStatus.wishlist), awaitItem())
        }
        assertTrue("add ${hailMary.title} wishlist" in library.asked)
    }
}
