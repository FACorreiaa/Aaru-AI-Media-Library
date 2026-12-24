package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.DiscoverRowKind
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryCounts
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.StatsTotals
import app.aaru.api.generated.models.UnfinishedEntry
import java.time.LocalDate
import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeRowsTest {
    private fun row(id: String, kind: DiscoverRowKind, empty: Boolean = false) = DiscoverRow(
        id,
        kind,
        id,
        if (empty) emptyList() else listOf(CatalogHit(MediaType.movie, id, false, ExternalIds()))
    )

    /** The web's (`aaru-client/src/lib/home/model.test.ts`). */
    private val rows = listOf(
        row("tv_trending", DiscoverRowKind.show),
        row("anime_season", DiscoverRowKind.anime),
        row("movies_trending", DiscoverRowKind.film),
        row("tv_on_air", DiscoverRowKind.show),
        row("books_trending", DiscoverRowKind.book),
        row("manga_trending", DiscoverRowKind.manga, empty = true),
        row("music_new", DiscoverRowKind.album)
    )

    private fun picked(vararg kept: MediaKind, from: List<DiscoverRow> = rows) =
        discoverForHome(from, kept.toList()).map { it.id }

    @Test
    fun `Discover leads with the kind kept most, one row for each`() = assertEquals(
        listOf("books_trending", "anime_season", "music_new"),
        picked(MediaKind.Anime, MediaKind.Book, MediaKind.Music, MediaKind.Book)
    )

    @Test
    fun `it fills from the same kinds first, then from any`() {
        assertEquals(listOf("tv_trending", "tv_on_air", "anime_season"), picked(MediaKind.Show))
        val firsts = listOf("tv_trending", "anime_season", "movies_trending")
        assertEquals("an empty row is no row", firsts, picked(MediaKind.Manga))
        assertEquals("an empty library", firsts, picked())
    }

    @Test
    fun `it leaves out a kind page's row, and a kind this app does not know`() {
        val others = listOf(
            row("books_classics", DiscoverRowKind.book).copy(kindPageOnly = true),
            row("games", DiscoverRowKind.unknown)
        )
        assertEquals(picked(MediaKind.Book), picked(MediaKind.Book, from = others + rows))
    }

    @Test
    fun `a ticked card moves on, or leaves when nothing more has aired`() {
        val next = continuing(1).copy(isFinale = true).ticked()
        assertEquals(
            continuing(1).copy(next = EpisodeRef(4, 4), nextName = null, remainingCount = 2, remainingMinutes = 93),
            next
        )
        assertEquals(0, continuing(1).copy(remainingMinutes = 20).ticked()?.remainingMinutes)
        assertEquals(140, continuing(1).copy(nextRuntimeMinutes = null).ticked()?.remainingMinutes)
        assertNull(continuing(1).copy(remainingCount = 1).ticked())
    }

    @Test
    fun `a pause is in whole weeks, one at least`() {
        val since = OffsetDateTime.parse("2026-12-01T12:00:00Z")
        val entry = UnfinishedEntry(item(1), show(1), UnfinishedEntry.Reason.stalled, since)
        assertEquals(1, entry.weeks(since.plusDays(2)))
        assertEquals(1, entry.weeks(since.plusDays(13)))
        assertEquals(6, entry.weeks(since.plusDays(45)))
    }

    @Test
    fun `counts by status and in all`() {
        val counts = LibraryCounts(1, 2, 3, 4, 5)
        assertEquals(listOf(2, 1, 3, 4, 5), statusTabs.map { counts[it] })
        assertEquals(15, counts.total)
        assertEquals(21, StatsTotals(9, 9, 9, 1, 2, 3, 4, 5, 6).finished)
        assertEquals(15, StatsTotals(9, 9, 9, 1, 2, 3, 4, 5).finished)
    }

    @Test
    fun `a release is a countdown, then a date, and out only in theaters`() {
        fun release(date: String?, row: String = "music_upcoming") = Release.of(date, row, LocalDate.of(2026, 12, 24))
        assertNull(release(null))
        assertNull(release("2026"))
        assertNull(release("2026-12-01"))
        assertEquals(Release.Out, release("2026-12-01", "movies_in_theaters"))
        assertEquals(Release.Today, release("2026-12-24"))
        assertEquals(Release.Tomorrow, release("2026-12-25"))
        assertEquals(Release.InDays(6), release("2026-12-30"))
        assertEquals(Release.On(LocalDate.of(2026, 12, 31), thisYear = true), release("2026-12-31"))
        assertEquals(Release.On(LocalDate.of(2027, 2, 1), thisYear = false), release("2027-02-01"))
    }

    @Test
    fun `the parts of a day`() {
        val hours = listOf(4, 5, 7, 8, 16, 17, 20, 21)
        val parts = listOf(
            Daypart.Night,
            Daypart.Morning,
            Daypart.Morning,
            Daypart.Day,
            Daypart.Day,
            Daypart.Evening,
            Daypart.Evening,
            Daypart.Night
        )
        assertEquals(parts, hours.map(Daypart::of))
    }
}
