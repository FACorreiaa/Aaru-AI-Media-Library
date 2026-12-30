package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.DiscoverRowKind
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class KindPageTest {
    private val shelf = LibraryStatus.entries.flatMap { status ->
        listOf(MediaType.book, MediaType.manga, MediaType.album).map { entry("$status $it", it, status) }
    }

    private fun statuses(kind: MediaKind) = kindShelves(shelf, kind).map { it.status }

    @Test
    fun `what is in progress leads, and only books keep what is paused and read`() {
        val both = listOf(LibraryStatus.inProgress, LibraryStatus.wishlist)
        assertEquals(both, statuses(MediaKind.Manga))
        assertEquals(both, statuses(MediaKind.Music))
        assertEquals(both + LibraryStatus.onHold + LibraryStatus.finished, statuses(MediaKind.Book))
    }

    @Test
    fun `a shelf has its kind only, twelve at most, and says how many there are`() {
        val planned = List(14) { entry("Book $it", MediaType.book, LibraryStatus.wishlist) }
        val (shown) = kindShelves(planned + entry("Dune", MediaType.movie), MediaKind.Book)
        assertEquals(planned.take(12) to 14, shown.first to shown.all)
        assertEquals(emptyList<KindShelf>(), kindShelves(planned, MediaKind.Manga))
    }

    @Test
    fun `a kind's rows are all of its own, also those Home leaves out`() {
        val hit = CatalogHit(MediaType.book, "Dune", false, ExternalIds(openLibrary = "1"))
        fun row(id: String, kind: DiscoverRowKind) = DiscoverRow(id, kind, id, listOf(hit))
        val rows = listOf(
            row("books_trending", DiscoverRowKind.book),
            row("music_new", DiscoverRowKind.album),
            row("books_classics", DiscoverRowKind.book).copy(kindPageOnly = true),
            row("books_science", DiscoverRowKind.book).copy(items = emptyList())
        )
        assertEquals(listOf("books_trending", "books_classics"), discoverOf(rows, MediaKind.Book).map { it.id })
        assertEquals(listOf("music_new"), discoverOf(rows, MediaKind.Music).map { it.id })
    }
}
