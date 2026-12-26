package app.aaru.feature.imports

import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportJob.Source
import app.aaru.api.generated.models.ImportJob.State
import app.aaru.api.generated.models.ImportRow
import app.aaru.api.generated.models.ImportRow.Outcome
import app.aaru.api.generated.models.ImportRowGuess
import app.aaru.api.generated.models.ImportStats
import app.aaru.api.generated.models.MediaType
import java.time.OffsetDateTime
import java.util.UUID

private val at = OffsetDateTime.parse("2026-12-26T09:00:00Z")

internal fun importJob(
    state: State,
    source: Source = Source.imdbCsv,
    file: String? = "ratings.csv",
    stats: ImportStats = ImportStats(1_214, 38, 702, 47),
    total: Int = 2_001,
    matched: Int = 2_001
) = ImportJob(
    UUID.nameUUIDFromBytes("$state $source $file".toByteArray()),
    source,
    state,
    stats,
    at,
    at,
    total,
    matched,
    filename = file
)

private val nothing = ImportStats(0, 0, 0, 0)
internal val queued = importJob(State.queued, Source.letterboxdCsv, "diary.csv", nothing, matched = 0)
internal val running = importJob(State.running, stats = nothing, matched = 840)
internal val planned = importJob(State.planned)
internal val imported =
    importJob(State.partial, Source.goodreadsCsv, "goodreads_library_export.csv").copy(actionId = UUID(0, 7))
internal val failed = importJob(State.failed, Source.trakt, null, nothing, 0, 0)
    .copy(errorSummary = "Trakt did not answer.")
internal val listens =
    importJob(State.planned, Source.lastfm, "ann", ImportStats(18_204, 0, 312, 0, ignored = 41), 18_557)

internal fun row(index: Int, title: String, outcome: Outcome, year: Int? = null) =
    ImportRow(index, title, MediaType.movie, outcome, year = year)

internal val lost = row(1, "The Lost Reel of Nowhere", Outcome.unmatched, 1931)
    .copy(reason = "No catalog entry matches “The Lost Reel of Nowhere” (1931).", guessable = true)
internal val club = row(2, "Fight Club!!", Outcome.create, 2009)
    .copy(guess = ImportRowGuess("Fight Club", byline = "1999"))
internal val prestige = row(3, "The Prestige", Outcome.create, 1996)
    .copy(guess = ImportRowGuess("The Prestige", byline = "2006"), leftOut = true)

internal val plan = ImportDetail(
    planned,
    listOf(
        lost,
        club,
        prestige,
        row(4, "Inception", Outcome.create, 2010),
        row(5, "Whiplash", Outcome.update, 2014),
        row(6, "Arrival", Outcome.skip, 2016)
    )
)

internal val code = StremioCode("ABCD", "https://link.stremio.com/?code=ABCD", "https://link.stremio.com/qr.png")
