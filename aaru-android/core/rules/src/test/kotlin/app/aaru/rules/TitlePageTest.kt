package app.aaru.rules

import app.aaru.api.generated.models.AlbumTrack
import app.aaru.api.generated.models.Episode
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.Season
import app.aaru.api.generated.models.ShowProgress
import app.aaru.api.generated.models.TitleDetail
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitlePageTest {
    private val now = Instant.parse("2026-12-24T12:00:00Z")

    private fun episode(season: Int, number: Int, airs: String?) =
        Episode(season, number, false, airsAt = airs?.let { OffsetDateTime.parse("${it}T00:00:00Z") })

    private fun show(status: TitleDetail.Status?, vararg seasons: Season) = TitleDetail(
        UUID(0, 1),
        MediaType.show,
        "Silo",
        false,
        ExternalIds(),
        status = status,
        seasons = seasons.toList()
    )

    private val silo = show(
        TitleDetail.Status.returning,
        Season(0, listOf(episode(0, 1, "2024-01-01"))),
        Season(2, listOf(episode(2, 1, "2026-12-24"), episode(2, 2, "2027-01-07"), episode(2, 3, null))),
        Season(1, listOf(episode(1, 1, "2025-01-01"), episode(1, 2, "2025-01-08")))
    )

    @Test
    fun `seasons go in order, specials last and in no count`() {
        assertEquals(listOf(1, 2, 0), silo.orderedSeasons.map { it.number })
        assertEquals(setOf(EpisodeRef(1, 1), EpisodeRef(1, 2), EpisodeRef(2, 1)), silo.aired(now))
        assertEquals(setOf(EpisodeRef(0, 1)), silo.aired(silo.orderedSeasons.last(), now))
    }

    @Test
    fun `an episode with no date has aired only when the show is over`() {
        val undated = episode(1, 1, null)
        assertFalse(silo.hasAired(undated, now))
        assertTrue(show(TitleDetail.Status.ended).hasAired(undated, now))
        assertTrue(show(TitleDetail.Status.canceled).hasAired(undated, now))
        assertTrue("today's has", silo.hasAired(episode(2, 1, "2026-12-24"), now))
    }

    @Test
    fun `previous and next cross seasons and stop at the ends`() {
        assertEquals(EpisodeRef(2, 1), silo.neighbour(EpisodeRef(1, 2), 1))
        assertEquals(EpisodeRef(1, 2), silo.neighbour(EpisodeRef(2, 1), -1))
        assertNull(silo.neighbour(EpisodeRef(1, 1), -1))
        assertNull(silo.neighbour(EpisodeRef(0, 1), 1))
        assertNull("not one of its episodes", silo.neighbour(EpisodeRef(9, 9), 1))
        assertEquals(2, silo.episode(EpisodeRef(2, 2))?.number)
        assertNull(silo.episode(EpisodeRef(3, 1)))
    }

    @Test
    fun `caught up says what airs next, and is never said of a show behind, finished or over`() {
        val level = entry("Silo") { copy(progress = ShowProgress(3, 3)) }
        assertEquals(EpisodeRef(2, 2), caughtUp(level, silo, now)?.next?.ref)
        assertEquals("before the page has loaded", CaughtUp(null), caughtUp(level, null, now))
        assertNull(caughtUp(level.copy(progress = ShowProgress(2, 3)), silo, now))
        assertNull(caughtUp(level.copy(progress = ShowProgress(0, 0)), silo, now))
        assertNull(caughtUp(level.copy(progress = null), silo, now))
        assertNull(caughtUp(level.copy(status = LibraryStatus.finished), silo, now))
        assertNull(caughtUp(level, show(TitleDetail.Status.ended), now))
    }

    @Test
    fun `the server says what can be watched again, and an older answer goes by the status`() {
        val done = entry("Heat") { copy(status = LibraryStatus.finished) }
        assertTrue(done.mayRevisit)
        assertFalse(done.copy(canRevisit = false).mayRevisit)
        assertTrue(done.copy(status = LibraryStatus.inProgress, canRevisit = true).mayRevisit)
        assertFalse(entry("Kid A", MediaType.album) { copy(status = LibraryStatus.finished) }.mayRevisit)
    }

    @Test
    fun `an album's discs and length`() {
        val tracks = listOf(AlbumTrack(2, 1, "c", 90_000), AlbumTrack(1, 2, "b", 60_000), AlbumTrack(1, 1, "a", 65_000))
        assertEquals(listOf("a", "b"), discs(tracks).first().tracks.map { it.name })
        assertEquals(listOf(1, 2), discs(tracks).map { it.number })
        assertEquals(4, albumMinutes(tracks))
        assertNull("one length is missing", albumMinutes(tracks + AlbumTrack(2, 2, "d")))
    }

    @Test
    fun `a region is two letters or none`() {
        assertEquals("PT", watchRegion("pt"))
        assertNull(watchRegion("419"))
        assertNull(watchRegion(""))
        assertNull(watchRegion(null))
    }
}
