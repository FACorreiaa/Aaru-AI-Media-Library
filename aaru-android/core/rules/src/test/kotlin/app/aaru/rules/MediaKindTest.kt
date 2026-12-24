package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class MediaKindTest {
    private fun hit(type: MediaType, ids: ExternalIds, isAnime: Boolean = false) =
        CatalogHit(type, "Dune", isAnime, ids, year = 1965)

    @Test
    fun `anime is its own kind, whether a show or a film`() {
        assertEquals(MediaKind.Anime, MediaKind.of(MediaType.show, isAnime = true))
        assertEquals(MediaKind.Anime, MediaKind.of(MediaType.movie, isAnime = true))
        assertEquals(MediaKind.Show, MediaKind.of(MediaType.show, isAnime = false))
        assertEquals(MediaKind.Film, MediaKind.of(MediaType.movie, isAnime = false))
        assertEquals(MediaKind.Manga, hit(MediaType.manga, ExternalIds(), isAnime = true).kind)
        assertEquals(MediaKind.Book, entry("Dune", MediaType.book).title.kind)
        assertEquals(MediaKind.Music, MediaKind.of(MediaType.album, isAnime = false))
        assertNull("a type this version does not know", MediaKind.of(MediaType.unknown, isAnime = false))
    }

    @Test
    fun `every status has a tab, and dropped is no way to add`() {
        assertEquals(LibraryStatus.entries.toSet(), statusTabs.toSet())
        assertFalse(LibraryStatus.dropped in addableStatuses)
        assertEquals(4, addableStatuses.size)
    }

    @Test
    fun `a result is known by its lowest provider id, else by its name and year`() {
        assertEquals("movie:imdb:tt1", hit(MediaType.movie, ExternalIds(tmdb = "9", imdb = "tt1")).key)
        assertEquals("book:Dune-1965", hit(MediaType.book, ExternalIds()).key)
    }

    @Test
    fun `finds the library's item by any id in common, within one type`() {
        val dune = entry("Dune", MediaType.movie) { about { copy(ids = ExternalIds(tmdb = "438631", imdb = "tt1")) } }
        val index = LibraryIndex(listOf(entry("Silo"), dune))
        assertEquals(dune.id, index.find(hit(MediaType.movie, ExternalIds(imdb = "tt1", trakt = "5"))))
        assertNull("TMDB numbers shows apart from films", index.find(hit(MediaType.show, ExternalIds(tmdb = "438631"))))
        assertNull("the same name is not the same title", index.find(hit(MediaType.movie, ExternalIds(tmdb = "841"))))
        assertNull(index.find(hit(MediaType.movie, ExternalIds())))
    }
}
