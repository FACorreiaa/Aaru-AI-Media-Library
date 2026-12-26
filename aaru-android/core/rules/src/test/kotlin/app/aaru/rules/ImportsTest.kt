package app.aaru.rules

import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportJob.Source
import app.aaru.api.generated.models.ImportJob.State
import app.aaru.api.generated.models.ImportRow
import app.aaru.api.generated.models.ImportRow.Outcome
import app.aaru.api.generated.models.ImportRowGuess
import app.aaru.api.generated.models.ImportStats
import app.aaru.api.generated.models.MediaType
import app.aaru.rules.ImportStep.Kind
import app.aaru.rules.ImportStep.State.Current
import app.aaru.rules.ImportStep.State.Done
import app.aaru.rules.ImportStep.State.Todo
import java.time.OffsetDateTime
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportsTest {
    private val at = OffsetDateTime.parse("2026-12-26T09:00:00Z")

    private fun job(state: State, source: Source = Source.imdbCsv, total: Int = 0, matched: Int = 0, day: Long = 0) =
        ImportJob(UUID(0, day), source, state, ImportStats(0, 0, 0, 0), at.plusDays(day), at, total, matched)

    private fun row(index: Int, outcome: Outcome, guessed: Boolean = false, leftOut: Boolean? = null) = ImportRow(
        index,
        "Row $index",
        MediaType.movie,
        outcome,
        leftOut = leftOut,
        guess = if (guessed) ImportRowGuess("Guess") else null
    )

    private fun ImportJob.states() = steps.map { it.state }

    @Test
    fun `a file waits, is matched, is checked, and then there are no more steps`() {
        val kinds = listOf(Kind.Read, Kind.Wait, Kind.Match, Kind.CheckLibrary, Kind.Review)
        assertEquals(kinds, job(State.queued, total = 6).steps.map { it.kind })
        assertEquals(listOf(Done, Current, Todo, Todo, Todo), job(State.queued, total = 6).states())
        assertEquals(listOf(Done, Done, Current, Todo, Todo), job(State.running, total = 6, matched = 2).states())
        assertEquals(listOf(Done, Done, Done, Current, Todo), job(State.running, total = 6, matched = 6).states())
        assertEquals(emptyList<ImportStep>(), job(State.planned, total = 6, matched = 6).steps)
        assertEquals(emptyList<ImportStep>(), job(State.unknown).steps)
    }

    @Test
    fun `an account is read once its turn comes`() {
        assertEquals(listOf(Todo, Current, Todo, Todo, Todo), job(State.queued, Source.trakt).states())
        assertEquals(listOf(Current, Done, Todo, Todo, Todo), job(State.running, Source.trakt).states())
    }

    @Test
    fun `listens are read and checked against the log`() {
        val kinds = listOf(Kind.Read, Kind.Wait, Kind.CheckLog, Kind.Review)
        assertEquals(kinds, job(State.queued, Source.lastfm).steps.map { it.kind })
        assertEquals(listOf(Todo, Current, Todo, Todo), job(State.queued, Source.lastfm).states())
        assertEquals(listOf(Current, Done, Todo, Todo), job(State.running, Source.listenbrainz, total = 200).states())
        assertEquals(listOf(Done, Current, Todo, Todo), job(State.queued, Source.spotifyJson, total = 7).states())
        assertEquals(listOf(Done, Done, Current, Todo), job(State.running, Source.youtubeTakeout, total = 7).states())
    }

    @Test
    fun `a plan is under way until it is approved`() {
        val underWay = State.entries.filter { job(it).isUnderWay }
        assertEquals(listOf(State.queued, State.running, State.planned), underWay)
        assertEquals(listOf(State.succeeded, State.partial), State.entries.filter { job(it).isImported })
        assertNull(job(State.running).matched)
        assertEquals(0.5f, job(State.running, total = 6, matched = 3).matched)
        assertEquals(1f, job(State.running, total = 6, matched = 9).matched)
    }

    @Test
    fun `Home tells of the newest import, and never of a capture`() {
        val old = job(State.succeeded, day = 1)
        val new = job(State.failed, day = 2)
        assertEquals(new, listOf(old, new, job(State.planned, Source.capture, day = 3)).newestImport())
        assertNull(emptyList<ImportJob>().newestImport())
    }

    @Test
    fun `only a guess, or a capture's row, is ticked, and only in a plan`() {
        val plan = job(State.planned)
        assertTrue(plan.canTick(row(0, Outcome.create, guessed = true)))
        assertFalse(plan.canTick(row(0, Outcome.create)))
        assertFalse(plan.canTick(row(0, Outcome.unmatched, guessed = true)))
        assertFalse(job(State.succeeded).canTick(row(0, Outcome.create, guessed = true)))
        assertTrue(job(State.planned, Source.capture).canTick(row(0, Outcome.update)))
    }

    @Test
    fun `there is nothing to approve once every row is left out`() {
        val capture = job(State.planned, Source.capture)
        val left = row(0, Outcome.create, leftOut = true)
        assertTrue(ImportDetail(capture, listOf(left, row(1, Outcome.skip))).isAllLeftOut)
        assertFalse(ImportDetail(capture, listOf(left, row(1, Outcome.create))).isAllLeftOut)
        assertFalse("its rows are not the user's to tick", ImportDetail(job(State.planned), emptyList()).isAllLeftOut)
    }

    @Test
    fun `a changed row takes its own place`() {
        val before = ImportDetail(job(State.planned), listOf(row(0, Outcome.create), row(1, Outcome.unmatched)))
        val after = before.with(job(State.partial), listOf(row(1, Outcome.create)))
        assertEquals(listOf(Outcome.create, Outcome.create), after.rows.map { it.outcome })
        assertEquals(State.partial, after.job.state)
        assertNull(after.listName)
        val listed = before.copy(rows = before.rows + row(2, Outcome.create).copy(lists = listOf("Hickman")))
        assertEquals("Hickman", listed.listName)
    }

    @Test
    fun `a row is looked for as what it is`() {
        val film = row(0, Outcome.unmatched)
        assertEquals(MediaKind.Film, job(State.planned).kindOf(film))
        assertEquals(MediaKind.Anime, job(State.planned, Source.malXml).kindOf(film))
        assertEquals(MediaKind.Anime, job(State.planned).kindOf(film.copy(ids = ExternalIds(anilist = "1"))))
        assertEquals(MediaKind.Manga, job(State.planned, Source.anilist).kindOf(film.copy(type = MediaType.manga)))
        assertNull(job(State.planned).kindOf(film.copy(type = MediaType.unknown)))
    }

    @Test
    fun `a listening history may be larger than an export`() {
        val large = ImportSource.entries.filter { it.mostBytes == MOST_HISTORY_BYTES }
        assertEquals(listOf(ImportSource.Spotify, ImportSource.YouTube), large)
        assertEquals(5 * 1024 * 1024, ImportSource.Imdb.mostBytes)
    }
}
