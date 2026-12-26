package app.aaru.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportRow
import app.aaru.api.generated.models.ImportRow.Outcome
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.SectionTitle
import app.aaru.design.numeral
import app.aaru.rules.MediaKind
import app.aaru.rules.canTick
import app.aaru.rules.kindOf

internal fun LazyListScope.rows(section: RowSection, job: ImportJob, guessing: Guessing?, on: RowCallbacks) {
    val planned = job.state == ImportJob.State.planned
    item("title ${section.outcome}") {
        Column(Modifier.padding(start = AaruSpace.large, end = AaruSpace.large, top = AaruSpace.xlarge)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(
                    stringResource(section.outcome.title(planned), numeral(section.kept)),
                    Modifier
                        .weight(1f)
                        .padding(vertical = AaruSpace.small)
                )
                if (section.guessable > 0 || (guessing != null && section.outcome == Outcome.unmatched)) {
                    MatchAll(guessing, on.onMatchAll)
                }
            }
            if (section.canTick) Note(stringResource(R.string.import_untick))
            if (section.outcome == Outcome.unmatched) {
                Note(stringResource(if (planned) R.string.import_find_planned else R.string.import_find_after))
            }
            if (section.all > section.rows.size) {
                Note(stringResource(R.string.import_showing, numeral(section.rows.size), numeral(section.all)))
            }
        }
    }
    items(section.rows, key = { it.index }) { RowLine(it, job, on, Modifier.animateItem()) }
}

private fun Outcome.title(planned: Boolean): Int = when (this) {
    Outcome.create -> if (planned) R.string.import_rows_create_planned else R.string.import_rows_create
    Outcome.update -> if (planned) R.string.import_rows_update_planned else R.string.import_rows_update
    else -> R.string.import_rows_unmatched
}

@Composable
private fun MatchAll(guessing: Guessing?, onMatchAll: () -> Unit) = TextButton(onMatchAll, enabled = guessing == null) {
    Text(
        if (guessing == null) {
            stringResource(R.string.import_match_all)
        } else {
            stringResource(R.string.import_matching, numeral(guessing.done), numeral(guessing.all))
        }
    )
}

/** What the file said, or what Aaru takes it for, with the tick that keeps it and the way to another title. */
@Composable
private fun RowLine(row: ImportRow, job: ImportJob, on: RowCallbacks, modifier: Modifier = Modifier) {
    val canTick = job.canTick(row)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(
                start = if (canTick) AaruSpace.xsmall else AaruSpace.large,
                end = AaruSpace.small,
                top = AaruSpace.small,
                bottom = AaruSpace.small
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (canTick) {
            val keep = stringResource(R.string.import_keep, row.name)
            Checkbox(
                checked = row.leftOut != true,
                onCheckedChange = { on.onLeaveOut(row, !it) },
                Modifier.semantics { contentDescription = keep }
            )
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            row.guess?.let {
                Poster(
                    it.posterUrl,
                    job.kindOf(row) ?: MediaKind.Film,
                    Modifier.width(40.dp),
                    MaterialTheme.shapes.extraSmall
                )
            }
            RowWords(row, Modifier.weight(1f))
        }
        when {
            row.outcome == Outcome.unmatched ->
                FindButton(R.string.import_find, stringResource(R.string.import_find_named, row.name)) {
                    on.onFind(row)
                }

            row.guess != null && job.state == ImportJob.State.planned ->
                FindButton(R.string.import_change, stringResource(R.string.import_change_named, row.title)) {
                    on.onFind(row)
                }
        }
    }
}

@Composable
private fun RowWords(row: ImportRow, modifier: Modifier = Modifier) {
    val guess = row.guess
    Column(modifier) {
        Text(
            guess?.title ?: row.name,
            color = if (row.leftOut == true) AaruTheme.colors.muted else AaruTheme.colors.ink,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        (if (guess == null) row.author else guess.byline)?.let { Muted(it, small = true) }
        if (guess == null) {
            row.reason?.let { Muted(it, small = true, lines = REASON_LINES) }
        } else {
            Muted(stringResource(R.string.import_guess_for, row.title), small = true)
        }
    }
}

@Composable
private fun FindButton(words: Int, spoken: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.semantics { contentDescription = spoken }) { Text(stringResource(words)) }

/** "Dune (2021)", as the file had it. */
private val ImportRow.name: String
    @Composable
    @ReadOnlyComposable
    get() = year?.let { stringResource(R.string.import_row_name, title, it) } ?: title

private const val REASON_LINES = 3
