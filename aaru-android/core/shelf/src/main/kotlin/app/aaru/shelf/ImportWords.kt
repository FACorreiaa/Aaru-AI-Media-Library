package app.aaru.shelf

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportJob.Source
import app.aaru.api.generated.models.ImportJob.State
import app.aaru.design.numeral
import app.aaru.rules.Captured
import app.aaru.rules.captured
import app.aaru.rules.isCapture
import app.aaru.rules.isListens
import app.aaru.rules.matched

/** Where an import came from. */
@get:StringRes
public val ImportJob.sourceName: Int
    get() = when (source) {
        Source.trakt -> R.string.import_source_trakt
        Source.stremio -> R.string.import_source_stremio
        Source.imdbCsv -> R.string.import_source_imdb
        Source.letterboxdCsv -> R.string.import_source_letterboxd
        Source.goodreadsCsv -> R.string.import_source_goodreads
        Source.kindleClippings -> R.string.import_source_kindle
        Source.catList, Source.catIcs -> R.string.import_source_cat
        Source.netflixCsv -> R.string.import_source_netflix
        Source.tvtimeCsv -> R.string.import_source_tvtime
        Source.malXml -> R.string.import_source_mal
        Source.anilist -> R.string.import_source_anilist
        Source.csv -> R.string.import_source_csv
        Source.capture -> R.string.import_source_capture
        Source.lastfm -> R.string.import_source_lastfm
        Source.listenbrainz -> R.string.import_source_listenbrainz
        Source.spotifyJson -> R.string.import_source_spotify
        Source.youtubeTakeout -> R.string.import_source_youtube
        Source.unknown -> R.string.import_source_unknown
    }

/** What the user calls it: the file's name, or the username it was read by. */
@Composable
@ReadOnlyComposable
public fun importName(job: ImportJob): String =
    if (job.isCapture) stringResource(R.string.import_capture_name) else job.filename ?: stringResource(job.sourceName)

/** How far it is, in a few words. */
@Composable
@ReadOnlyComposable
public fun importStateWords(job: ImportJob): String = when (job.state) {
    State.queued ->
        stringResource(if (job.errorSummary == null) R.string.import_state_queued else R.string.import_state_retrying)

    State.running -> matchingWords(job)

    State.planned ->
        job.captured?.takeIf { job.isCapture }?.let { captureWords(it) }
            ?: stringResource(R.string.import_state_planned)

    State.succeeded -> stringResource(R.string.import_state_imported)

    State.partial -> stringResource(R.string.import_state_partial, numeral(job.stats.unmatched))

    State.failed -> stringResource(R.string.import_state_failed)

    State.unknown -> stringResource(R.string.import_state_unknown)
}

/** "Add 7 · 2 need a pick". */
@Composable
@ReadOnlyComposable
public fun captureWords(plan: Captured): String = when (plan) {
    is Captured.Found -> listOfNotNull(
        if (plan.adds > 0) stringResource(R.string.capture_adds, numeral(plan.adds)) else null,
        if (plan.picks > 0) pluralStringResource(R.plurals.capture_picks, plan.picks, numeral(plan.picks)) else null
    ).joinToString(" · ")

    Captured.AllThere -> stringResource(R.string.capture_all_there)

    Captured.NothingChosen -> stringResource(R.string.capture_nothing)
}

@Composable
@ReadOnlyComposable
private fun matchingWords(job: ImportJob): String {
    val matched = job.matched
    return when {
        job.isListens -> stringResource(R.string.import_state_listens)
        matched == null -> stringResource(R.string.import_state_matching)
        else -> stringResource(R.string.import_state_matching_percent, (matched * PERCENT).toInt())
    }
}

private const val PERCENT = 100
