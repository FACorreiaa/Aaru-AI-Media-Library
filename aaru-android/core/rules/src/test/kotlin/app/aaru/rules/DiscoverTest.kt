package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.DiscoverRowKind
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaType
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverTest {
    private fun hit(title: String, id: String, type: MediaType = MediaType.show, anime: Boolean = false) =
        CatalogHit(type, title, anime, ExternalIds(tmdb = id))

    private val severance = hit("Severance", "1")
    private val frieren = hit("Frieren: Beyond Journey's End", "2", anime = true)
    private val dune = hit("Dune", "3", MediaType.movie)
    private val rows = listOf(
        DiscoverRow("tv_trending", DiscoverRowKind.show, "Trending shows", listOf(severance, frieren)),
        DiscoverRow("books_trending", DiscoverRowKind.book, "Books", listOf(hit("Dune", "4", MediaType.book))),
        DiscoverRow("tv_new", DiscoverRowKind.show, "New shows", emptyList()),
        DiscoverRow("anime_season", DiscoverRowKind.anime, "Fall 2026 anime", listOf(frieren)),
        DiscoverRow("later", DiscoverRowKind.unknown, "Later", listOf(dune)),
        DiscoverRow("movies_in_theaters", DiscoverRowKind.film, "In theaters", listOf(dune))
    )

    @Test
    fun `Today has films, shows and anime in the server's order, and no empty row`() = assertEquals(
        listOf("tv_trending", "anime_season", "movies_in_theaters"),
        discoverToday(rows).map { it.id }
    )

    @Test
    fun `the filter finds a title once, under the first row that has it`() {
        val shown = discoverToday(rows)
        assertEquals(listOf(DiscoverMatch("tv_trending", frieren)), discoverMatches(shown, "fri"))
        assertEquals(listOf(DiscoverMatch("movies_in_theaters", dune)), discoverMatches(shown, " Dune "))
        assertEquals(emptyList<DiscoverMatch>(), discoverMatches(shown, "nothing"))
    }

    @Test
    fun `only the providers of what is shown are credited`() {
        assertEquals(listOf("TMDB", "AniList"), discoverProviders(discoverToday(rows)))
        assertEquals(listOf("AniList"), discoverProviders(rows.filter { it.id == "anime_season" }))
    }

    @Test
    fun `a region is a country's two letters or none`() {
        assertEquals("PT", regionOf(Locale.forLanguageTag("en-PT")))
        assertNull(regionOf(Locale.forLanguageTag("es-419")))
        assertNull(regionOf(Locale.ENGLISH))
    }

    @Test
    fun `seasons follow each other over the turn of the year`() {
        val fall = SeasonOfYear.of(LocalDate.of(2026, 12, 30))
        assertEquals(SeasonOfYear(Season.Fall, 2026), fall)
        assertEquals(SeasonOfYear(Season.Winter, 2027), fall.shifted(1))
        assertEquals(fall, fall.shifted(1).shifted(-1))
        assertEquals(SeasonOfYear(Season.Winter, 2026), SeasonOfYear.of(LocalDate.of(2026, 3, 31)))
        assertEquals("OCTOBER DECEMBER", "${Season.Fall.first} ${Season.Fall.last}")
    }

    @Test
    fun `seasons are listed from 1970 to the end of next year`() {
        val today = LocalDate.of(2026, 12, 30)
        assertTrue(SeasonOfYear(Season.Winter, 1970).isListed(today))
        assertFalse(SeasonOfYear(Season.Winter, 1970).shifted(-1).isListed(today))
        assertTrue(SeasonOfYear(Season.Fall, 2027).isListed(today))
        assertFalse(SeasonOfYear(Season.Fall, 2027).shifted(1).isListed(today))
    }
}
