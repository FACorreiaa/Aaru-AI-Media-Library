package app.aaru.rules

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.rules.CalendarFilter.Episodes
import app.aaru.rules.CalendarFilter.Kind
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The web's own cases (`aaru-client/src/lib/calendar`), so the clients agree. */
class CalendarLookTest {
    private val newYork = ZoneId.of("America/New_York")

    private fun entry(
        show: Int = 1,
        number: Int = 2,
        at: String = "2026-10-14T00:00:00Z",
        known: Boolean = false,
        season: Int = 1
    ) = airing(show, at, known).copy(season = season, number = number, runtimeMinutes = 45)

    private fun CalendarEntry.on(network: String?) = copy(title = title.copy(network = network))

    @Test
    fun `hides watched, keeps premieres or finales, and splits anime from shows`() {
        val premiere = entry(number = 1).copy(kind = CalendarEntry.Kind.premiere)
        val finale = entry(number = 12).copy(kind = CalendarEntry.Kind.finale, watched = true)
        val anime = entry(show = 2).let { it.copy(title = it.title.copy(isAnime = true)) }
        fun shown(filter: CalendarFilter) = listOf(premiere, finale, anime).filter(filter::matches)
        assertEquals(listOf(premiere, finale, anime), shown(CalendarFilter()))
        assertEquals(listOf(premiere, anime), shown(CalendarFilter(hidesWatched = true)))
        assertEquals(listOf(premiere), shown(CalendarFilter(episodes = Episodes.Premieres)))
        assertEquals(listOf(finale), shown(CalendarFilter(episodes = Episodes.Finales)))
        assertEquals(listOf(anime), shown(CalendarFilter(kind = Kind.Anime)))
        assertEquals(listOf(premiere, finale), shown(CalendarFilter(kind = Kind.Shows)))
        assertFalse(CalendarFilter().isActive)
        assertTrue(CalendarFilter(kind = Kind.Anime).isActive)
    }

    @Test
    fun `a date alone keeps its day everywhere, and a time is on the user's`() {
        val dated = entry(at = "2026-10-16T00:00:00Z")
        val timed = entry(show = 2, at = "2026-10-16T02:00:00Z", known = true)
        val sameDay = entry(show = 3, at = "2026-10-16T20:00:00Z", known = true)
        val days = listOf(sameDay, timed, dated).byDay(newYork)
        assertEquals(listOf(timed), days[LocalDate.parse("2026-10-15")])
        assertEquals("no known time first", listOf(dated, sameDay), days[LocalDate.parse("2026-10-16")])
    }

    @Test
    fun `the busiest channel first, then by name, and no channel last`() {
        val channels = listOf(
            entry(number = 1).on(null),
            entry(number = 2).on("  "),
            entry(number = 3).on(null),
            entry(number = 1).on("HBO"),
            entry(number = 1).on("Netflix"),
            entry(number = 2).on("Netflix "),
            entry(number = 1).on("Apple TV+")
        ).byChannel()
        assertEquals(listOf("Netflix", "Apple TV+", "HBO", null), channels.map { it.name })
        assertEquals(listOf(2, 1, 1, 3), channels.map { it.entries.size })
        assertEquals(emptyList<AiringChannel>(), emptyList<CalendarEntry>().byChannel())
    }

    @Test
    fun `a channel's episodes go by air time, then season and number`() {
        val entries = listOf(
            entry(at = "2026-10-17T01:00:00Z", season = 1, number = 1),
            entry(at = "2026-10-16T00:00:00Z", season = 2, number = 2),
            entry(at = "2026-10-16T00:00:00Z", season = 2, number = 1),
            entry(at = "2026-10-16T00:00:00Z", season = 1, number = 9)
        )
        val order = entries.byChannel().single().entries.map { it.season to it.number }
        assertEquals(listOf(1 to 9, 2 to 1, 2 to 2, 1 to 1), order)
    }

    @Test
    fun `missed is what aired without a tick, the oldest miss first`() {
        val missed = listOf(
            entry(number = 3, at = "2026-10-20T00:00:00Z"),
            entry(number = 2, at = "2026-10-13T00:00:00Z"),
            entry(number = 4, at = "2026-10-27T00:00:00Z"),
            entry(number = 1, at = "2026-10-06T00:00:00Z").copy(watched = true),
            entry(show = 2, at = "2026-10-18T15:00:00Z", known = true)
        ).missed(Instant.parse("2026-10-21T12:00:00Z"))
        assertEquals(listOf(item(1), item(2)), missed.map { it.item })
        assertEquals(listOf(2, 3), missed.first().episodes.map { it.number })
        assertEquals(90, missed.first().minutes)
        val unknown = missed.first().copy(episodes = missed.first().episodes + entry().copy(runtimeMinutes = null))
        assertNull(unknown.minutes)
    }

    @Test
    fun `a first season opens with a premiere, a later one is a new season`() {
        val premiere = entry(season = 1).copy(kind = CalendarEntry.Kind.premiere)
        assertEquals(AiringBadge.Premiere, premiere.badge)
        assertEquals(AiringBadge.NewSeason, premiere.copy(season = 2).badge)
        assertEquals(AiringBadge.Finale, premiere.copy(kind = CalendarEntry.Kind.finale).badge)
        assertNull(premiere.copy(kind = CalendarEntry.Kind.regular).badge)
        assertNull(premiere.copy(kind = CalendarEntry.Kind.unknown).badge)
    }

    @Test
    fun `an episode is itself whatever else changes, and has aired from its time on`() {
        val entry = entry(at = "2026-10-14T00:00:00Z")
        assertEquals(entry.key, entry.copy(watched = true, airsAt = OffsetDateTime.parse("2026-11-01T00:00Z")).key)
        assertTrue(entry.hasAired(Instant.parse("2026-10-14T00:00:00Z")))
        val before = Instant.parse("2026-10-13T23:59:59Z")
        assertFalse(entry.hasAired(before))
        assertFalse(entry.canMark(before))
        assertTrue("a mark can always be taken off", entry.copy(watched = true).canMark(before))
    }
}
