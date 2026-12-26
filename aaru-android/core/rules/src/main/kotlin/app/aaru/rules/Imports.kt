package app.aaru.rules

import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportJob.Source
import app.aaru.api.generated.models.ImportJob.State
import app.aaru.api.generated.models.ImportRow
import app.aaru.api.generated.models.ImportRow.Outcome

/** Where the Import page lists a source, by what it holds. */
public enum class ImportGroup { Screen, Books, AnimeAndManga, AnythingElse, Music }

/** What a source asks for. A [History] file is past listening: larger, and it never touches the library. */
public enum class ImportAsk { Export, History, Username, OwnPage }

/**
 * What the Import page offers, in `CLAUDE.md`'s import order inside each group (UX-026). Trakt is not
 * among them: it is connected first.
 */
public enum class ImportSource(public val group: ImportGroup, public val asks: ImportAsk) {
    Stremio(ImportGroup.Screen, ImportAsk.OwnPage),
    Imdb(ImportGroup.Screen, ImportAsk.Export),
    Letterboxd(ImportGroup.Screen, ImportAsk.Export),
    Cat(ImportGroup.Screen, ImportAsk.OwnPage),
    Netflix(ImportGroup.Screen, ImportAsk.Export),
    TvTime(ImportGroup.Screen, ImportAsk.Export),
    Goodreads(ImportGroup.Books, ImportAsk.Export),
    Kindle(ImportGroup.Books, ImportAsk.Export),
    MyAnimeList(ImportGroup.AnimeAndManga, ImportAsk.Export),
    AniList(ImportGroup.AnimeAndManga, ImportAsk.Username),
    AnyCsv(ImportGroup.AnythingElse, ImportAsk.Export),
    LastFm(ImportGroup.Music, ImportAsk.Username),
    ListenBrainz(ImportGroup.Music, ImportAsk.Username),
    Spotify(ImportGroup.Music, ImportAsk.History),
    YouTube(ImportGroup.Music, ImportAsk.History);

    /** The most the server takes, so a larger file is not read into memory first. */
    public val mostBytes: Int get() = if (asks == ImportAsk.History) MOST_HISTORY_BYTES else MOST_EXPORT_BYTES
}

public const val MOST_EXPORT_BYTES: Int = 5 * 1024 * 1024
public const val MOST_HISTORY_BYTES: Int = 24 * 1024 * 1024

/** Still changing on the server. */
public val ImportJob.isWorking: Boolean get() = state == State.queued || state == State.running

/** Not finished: still matching, or a plan that waits for the user's yes. */
public val ImportJob.isUnderWay: Boolean get() = isWorking || state == State.planned

/** Approved, all of it or all that was matched. */
public val ImportJob.isImported: Boolean get() = state == State.succeeded || state == State.partial

/** Past listening (MUS-004): it goes to the listening log, has no rows, and is undone by itself. */
public val ImportJob.isListens: Boolean
    get() = source in setOf(Source.lastfm, Source.listenbrainz, Source.spotifyJson, Source.youtubeTakeout)

public val ImportJob.isCapture: Boolean get() = source == Source.capture

/** Read from an account over there, page by page, and not from a file. */
public val ImportJob.isFromAccount: Boolean
    get() = source in setOf(Source.trakt, Source.anilist, Source.lastfm, Source.listenbrainz)

/** How far matching is, from 0 to 1. Null until it is known how much there is. */
public val ImportJob.matched: Float?
    get() = if (rowsTotal > 0) (rowsMatched.toFloat() / rowsTotal).coerceIn(0f, 1f) else null

/** The one Home tells of. A capture is not an import to whoever made it. */
public fun List<ImportJob>.newestImport(): ImportJob? = filterNot { it.isCapture }.maxByOrNull { it.createdAt }

/** One step of an import that is being worked on (IMP-017). */
public data class ImportStep(val kind: Kind, val state: State) {
    public enum class Kind { Read, Wait, Match, CheckLibrary, CheckLog, Review }

    public enum class State { Done, Current, Todo }
}

/** In order, and none once it has a plan or has ended. The same steps as iPhone's and the web's. */
public val ImportJob.steps: List<ImportStep>
    get() = when {
        !isWorking -> emptyList()
        isListens -> listenSteps
        else -> librarySteps
    }

private val ImportJob.librarySteps: List<ImportStep>
    get() {
        val running = state == State.running
        val known = rowsTotal > 0
        val checking = running && known && rowsMatched >= rowsTotal
        return listOf(
            ImportStep(ImportStep.Kind.Read, step(done = known, current = running)),
            ImportStep(ImportStep.Kind.Wait, step(done = running, current = true)),
            ImportStep(ImportStep.Kind.Match, step(done = checking, current = running && known)),
            ImportStep(ImportStep.Kind.CheckLibrary, step(done = false, current = checking)),
            ImportStep(ImportStep.Kind.Review, ImportStep.State.Todo)
        )
    }

private val ImportJob.listenSteps: List<ImportStep>
    get() {
        val running = state == State.running
        // An account is read page by page while it runs; a file was read when it came.
        return listOf(
            ImportStep(ImportStep.Kind.Read, step(done = !isFromAccount, current = running)),
            ImportStep(ImportStep.Kind.Wait, step(done = running, current = true)),
            ImportStep(ImportStep.Kind.CheckLog, step(done = false, current = running && !isFromAccount)),
            ImportStep(ImportStep.Kind.Review, ImportStep.State.Todo)
        )
    }

private fun step(done: Boolean, current: Boolean): ImportStep.State = when {
    done -> ImportStep.State.Done
    current -> ImportStep.State.Current
    else -> ImportStep.State.Todo
}

/** Whether the user says of this row if it goes in: all of a capture, and each guess, which is theirs to check. */
public fun ImportJob.canTick(row: ImportRow): Boolean = state == State.planned &&
    (row.outcome == Outcome.create || row.outcome == Outcome.update) &&
    (isCapture || row.guess != null)

/** Every row there is a say over is left out: the server refuses to approve nothing. */
public val ImportDetail.isAllLeftOut: Boolean
    get() = rows.filter(job::canTick).let { rows -> rows.isNotEmpty() && rows.all { it.leftOut == true } }

/** The list the plan's titles are saved to, in order. */
public val ImportDetail.listName: String? get() = rows.firstNotNullOfOrNull { it.lists?.firstOrNull() }

/** [changed] rows in the place of what they were, with the counts they make. */
public fun ImportDetail.with(job: ImportJob, changed: List<ImportRow>): ImportDetail {
    val by = changed.associateBy { it.index }
    return copy(job = job, rows = rows.map { by[it.index] ?: it })
}

/** Where to look for the title a row means. MyAnimeList's and AniList's rows are anime when they are not manga. */
public fun ImportJob.kindOf(row: ImportRow): MediaKind? {
    val isAnime = source == Source.malXml || source == Source.anilist ||
        row.ids?.anilist != null || row.ids?.mal != null
    return MediaKind.of(row.type, isAnime)
}
