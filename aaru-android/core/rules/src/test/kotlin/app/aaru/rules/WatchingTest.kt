package app.aaru.rules

import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryRunSummary
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.ShowProgress
import app.aaru.api.generated.models.UpcomingEpisode
import app.aaru.api.generated.models.WatchingItem
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cases of the iPhone's `WatchingListTests`. */
class WatchingTest {
    /** A Friday, west of UTC, so that a date alone and the day here are told apart. */
    private val now = ZonedDateTime.parse("2026-12-25T12:00:00-05:00[America/New_York]")

    private fun daysAgo(days: Long): OffsetDateTime = now.minusDays(days).toOffsetDateTime()

    /** One title in progress. [watched] below [aired] leaves a next episode. */
    private fun item(
        name: String,
        type: MediaType = MediaType.show,
        anime: Boolean = false,
        watched: Int = 1,
        aired: Int = 3,
        seen: Long = 1,
        newest: Long? = null
    ): WatchingItem {
        val next = if (watched < aired) EpisodeRef(1, watched + 1) else null
        val entry = entry(name, type) {
            copy(
                lastWatchedAt = daysAgo(seen),
                progress = if (type == MediaType.show) ShowProgress(watched, aired, next) else null
            ).about { copy(isAnime = anime) }
        }
        return WatchingItem(
            entry,
            nextName = next?.let { "The Arrival" },
            remainingCount = entry.progress?.let { aired - watched },
            latestAiredAt = newest?.let(::daysAgo)
        )
    }

    private fun airs(at: String, known: Boolean = true) = UpcomingEpisode(2, 3, OffsetDateTime.parse(at), known)

    private fun list(vararg items: WatchingItem, entries: List<LibraryEntry> = items.map { it.entry }) =
        WatchingList.of(
            nowTitles(entries).find { it.group == NowGroup.Watching },
            items.associateBy { it.entry.id },
            now
        )

    private fun WatchingSection.names() = rows.map { it.item.entry.title.title }

    @Test
    fun `the section watched last comes first`() {
        val list = list(item("FROM", seen = 5), item("Frieren", anime = true, seen = 1))
        assertEquals(listOf(true, false), list.sections.map { it.isAnime })
        assertEquals(listOf(MediaKind.Anime, MediaKind.Show), list.sections.map { it.kind })
    }

    @Test
    fun `a section with nothing in it is left out, and a backlog alone is something`() {
        assertEquals(listOf(false), list(item("FROM")).sections.map { it.isAnime })
        assertTrue(list().isEmpty)
        val untouched = list(entries = listOf(item("Andor").entry.copy(inBacklog = true)))
        assertEquals(WatchingList(backlog = 1), untouched)
        assertFalse(untouched.isEmpty)
    }

    @Test
    fun `a new episode leads, then what was watched last`() {
        val section = list(
            item("Last month", seen = 30, newest = 200),
            item("New this week", seen = 60, newest = 6),
            item("Not aired yet", seen = 70, newest = -1),
            item("Eight days old", seen = 90, newest = 8),
            item("Yesterday", seen = 1, newest = 40)
        ).sections.single()
        assertEquals(
            listOf("New this week", "Yesterday", "Last month", "Not aired yet", "Eight days old"),
            section.names()
        )
        assertEquals(listOf(true, false, false, false, false), section.rows.map { it.isNew })
        assertEquals(4, section.first.size)
        assertTrue(section.hasMore)
    }

    @Test
    fun `shows that are up to date go last, the next to air first, with nothing to mark`() {
        val section = list(
            item("Undated", watched = 3, seen = 0),
            item("In January", watched = 3, seen = 1).copy(nextAiring = airs("2027-01-09T12:00:00-05:00")),
            item("On Tuesday", watched = 3, seen = 2).copy(nextAiring = airs("2026-12-29T12:00:00-05:00")),
            item("FROM", seen = 50)
        ).sections.single()
        assertEquals(listOf("FROM", "On Tuesday", "In January", "Undated"), section.names())
        assertEquals(listOf(true, false, false, false), section.rows.map { it.isPlayable })
        assertEquals(
            listOf(
                WatchingLine.Next(EpisodeRef(1, 2), "The Arrival"),
                WatchingLine.Airs(EpisodeRef(2, 3), AirDay.Weekday(DayOfWeek.TUESDAY)),
                WatchingLine.Airs(EpisodeRef(2, 3), AirDay.On(LocalDate.of(2027, 1, 9), near = true)),
                WatchingLine.CaughtUp
            ),
            section.rows.map { it.line }
        )
        assertEquals(listOf(2, null, null, null), section.rows.map { it.left })
        assertFalse(section.hasMore)
    }

    @Test
    fun `an air date reads as a day`() {
        fun day(at: String, known: Boolean = true) = AirDay.of(OffsetDateTime.parse(at), known, now)
        assertEquals(AirDay.Today, day("2026-12-25T23:00:00-05:00"))
        assertEquals("aired since it was read", AirDay.Today, day("2026-12-24T23:00:00-05:00"))
        assertEquals(AirDay.Tomorrow, day("2026-12-26T12:00:00-05:00"))
        assertEquals(AirDay.Weekday(DayOfWeek.THURSDAY), day("2026-12-31T12:00:00-05:00"))
        assertEquals(AirDay.On(LocalDate.of(2027, 1, 1), near = true), day("2027-01-01T12:00:00-05:00"))
        assertEquals(AirDay.On(LocalDate.of(2027, 11, 1), near = false), day("2027-11-01T12:00:00-05:00"))
        assertEquals("a date alone is that date", AirDay.Tomorrow, day("2026-12-26T00:00:00Z", known = false))
        assertEquals("a time is the evening before here", AirDay.Today, day("2026-12-26T00:00:00Z"))
    }

    @Test
    fun `a film sits with TV and can be marked`() {
        val section = list(item("Arrival", MediaType.movie), item("FROM")).sections.single()
        assertTrue(section.hasFilms)
        assertNull("the page behind it holds every kind", section.kind)
        assertEquals(listOf(true, true), section.rows.map { it.isPlayable })
        assertEquals(WatchingLine.Progress, section.rows.first { it.item.kind == MediaKind.Film }.line)
        assertFalse(list(item("FROM")).sections.single().hasFilms)
    }

    @Test
    fun `a tick shows before the facts catch up`() {
        val before = item("FROM", watched = 1, newest = 2)
        val row = list(before, entries = listOf(item("FROM", watched = 2).entry)).sections.single().rows.single()
        assertEquals(WatchingLine.Next(EpisodeRef(1, 3), name = null), row.line)
        assertEquals(1, row.left)
    }

    @Test
    fun `a rewatch says how far it is, and nothing about the first watch`() {
        val seen = item("Dark", watched = 3, newest = 2).copy(nextAiring = airs("2026-12-29T12:00:00-05:00"))
        val run = LibraryRunSummary(UUID(0, 1), daysAgo(3), progress = ShowProgress(1, 3, EpisodeRef(1, 2)))
        val row = list(seen, entries = listOf(seen.entry.copy(activeRun = run))).sections.single().rows.single()
        assertTrue(row.isPlayable)
        assertFalse(row.isNew)
        assertEquals(WatchingLine.Progress to null, row.line to row.left)
    }

    @Test
    fun `without facts it still says the next episode and what is left`() {
        val watching = nowTitles(listOf(item("FROM").entry)).single()
        val row = WatchingList.of(watching, emptyMap(), now).sections.single().rows.single()
        assertEquals(WatchingLine.Next(EpisodeRef(1, 2), name = null), row.line)
        assertEquals(2, row.left)
        assertEquals(WatchingList(), WatchingList.of(null, emptyMap(), now))
    }
}
