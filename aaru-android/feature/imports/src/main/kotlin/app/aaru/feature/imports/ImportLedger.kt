package app.aaru.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import app.aaru.api.generated.models.ImportJob
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.design.card
import app.aaru.design.numeral
import app.aaru.rules.ImportStep
import app.aaru.rules.isCapture
import app.aaru.rules.isFromAccount
import app.aaru.rules.isListens
import app.aaru.rules.matched
import app.aaru.rules.steps
import app.aaru.shelf.sourceName

/** What an import has been through and what is left (IMP-017). Nothing loops: the bar moves only when the count does. */
@Composable
internal fun ImportLedger(job: ImportJob, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .card()
            .padding(AaruSpace.large),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.large)
    ) {
        job.steps.forEach { StepRow(it, job) }
    }
}

@Composable
private fun StepRow(step: ImportStep, job: ImportJob) {
    val colors = AaruTheme.colors
    val todo = step.state == ImportStep.State.Todo
    val how = stringResource(step.state.words)
    Row(
        Modifier.semantics(mergeDescendants = true) { stateDescription = how },
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        Icon(
            painterResource(step.state.icon),
            contentDescription = null,
            tint = if (todo) colors.muted else colors.accent
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
            Text(
                stepWords(step.kind, job),
                color = if (todo) colors.muted else colors.ink,
                fontWeight = if (todo) FontWeight.Normal else FontWeight.Medium
            )
            stepNote(step, job)?.let { Note(it) }
            if (step.kind == ImportStep.Kind.Match && step.state == ImportStep.State.Current) {
                LinearProgressIndicator({ job.matched ?: 0f }, Modifier.fillMaxWidth())
            }
        }
    }
}

private val ImportStep.State.words: Int
    get() = when (this) {
        ImportStep.State.Done -> R.string.import_step_done
        ImportStep.State.Current -> R.string.import_step_current
        ImportStep.State.Todo -> R.string.import_step_todo
    }

private val ImportStep.State.icon: Int
    get() = when (this) {
        ImportStep.State.Done -> Design.drawable.ic_check_circle
        ImportStep.State.Current -> R.drawable.ic_current
        ImportStep.State.Todo -> Design.drawable.ic_circle
    }

@Composable
@ReadOnlyComposable
private fun stepWords(kind: ImportStep.Kind, job: ImportJob): String = when (kind) {
    ImportStep.Kind.Read -> when {
        job.isCapture -> stringResource(R.string.import_step_read_capture)
        !job.isFromAccount -> stringResource(R.string.import_step_read_file)
        job.isListens -> stringResource(R.string.import_step_read_listens, stringResource(job.sourceName))
        else -> stringResource(R.string.import_step_read_library, stringResource(job.sourceName))
    }

    ImportStep.Kind.Wait -> stringResource(R.string.import_step_wait)

    ImportStep.Kind.Match -> stringResource(R.string.import_step_match)

    ImportStep.Kind.CheckLibrary -> stringResource(R.string.import_step_library)

    ImportStep.Kind.CheckLog -> stringResource(R.string.import_step_log)

    ImportStep.Kind.Review -> stringResource(R.string.import_step_review)
}

@Composable
@ReadOnlyComposable
private fun stepNote(step: ImportStep, job: ImportJob): String? {
    val current = step.state == ImportStep.State.Current
    return when (step.kind) {
        ImportStep.Kind.Read -> readNote(job, current)

        ImportStep.Kind.Wait -> when {
            !current -> null

            else ->
                job.errorSummary?.let { stringResource(R.string.import_step_paused, it) }
                    ?: stringResource(R.string.import_step_wait_note)
        }

        ImportStep.Kind.Match -> when (step.state) {
            ImportStep.State.Done -> stringResource(R.string.import_all_of, entries(job))

            ImportStep.State.Current ->
                stringResource(R.string.import_x_of_y, numeral(job.rowsMatched), numeral(job.rowsTotal))

            ImportStep.State.Todo -> null
        }

        ImportStep.Kind.Review -> stringResource(R.string.import_step_review_note)

        ImportStep.Kind.CheckLibrary, ImportStep.Kind.CheckLog -> null
    }
}

/** An account's plays are counted while they are read, page by page. */
@Composable
@ReadOnlyComposable
private fun readNote(job: ImportJob, current: Boolean): String? = when {
    job.rowsTotal == 0 -> null

    !job.isListens -> entries(job)

    else -> {
        val plays = pluralStringResource(R.plurals.import_plays, job.rowsTotal, numeral(job.rowsTotal))
        if (current) stringResource(R.string.import_so_far, plays) else plays
    }
}

@Composable
@ReadOnlyComposable
private fun entries(job: ImportJob): String =
    pluralStringResource(R.plurals.import_entries, job.rowsTotal, numeral(job.rowsTotal))
