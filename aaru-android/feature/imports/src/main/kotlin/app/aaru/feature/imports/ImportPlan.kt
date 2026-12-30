package app.aaru.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.api.generated.models.ImportJob
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.MainButton
import app.aaru.design.OutlineButton
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.card
import app.aaru.design.numeral
import app.aaru.rules.isCapture
import app.aaru.rules.isListens

@Composable
internal fun Counts(job: ImportJob) {
    val planned = job.state == ImportJob.State.planned
    val stats = job.stats
    val lines = if (job.isListens) {
        listOf(
            (if (planned) R.string.import_count_new_listens else R.string.import_count_added) to stats.created,
            R.string.import_count_in_log to stats.skipped,
            R.string.import_count_left_out to (stats.ignored ?: 0)
        )
    } else {
        listOf(
            (if (planned) R.string.import_count_new else R.string.import_count_added) to stats.created,
            (if (planned) R.string.import_count_filled else R.string.import_count_updated) to stats.updated,
            R.string.import_count_there to stats.skipped,
            R.string.import_count_unmatched to stats.unmatched
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        SectionTitle(stringResource(if (planned) R.string.import_plan else R.string.import_result))
        Column(
            Modifier
                .fillMaxWidth()
                .card()
                .padding(AaruSpace.large),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
        ) {
            lines.forEach { (words, count) -> CountLine(stringResource(words), count) }
        }
    }
}

@Composable
private fun CountLine(name: String, count: Int) = Row(Modifier.semantics(mergeDescendants = true) { }) {
    Text(name, Modifier.weight(1f))
    Text(numeral(count), fontWeight = FontWeight.SemiBold)
}

@Composable
internal fun Decide(state: ImportState, job: ImportJob, on: ImportCallbacks, onDiscard: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        when {
            job.state == ImportJob.State.planned -> {
                Approve(state, job, on.plan.onApprove)
                Remove(
                    if (job.isCapture) R.string.import_discard_capture else R.string.import_discard,
                    state.deciding,
                    onDiscard
                )
                Note(stringResource(if (job.isListens) R.string.import_listens_note else R.string.import_one_step))
            }

            job.isListens -> {
                Remove(R.string.import_undo_listens, state.deciding, on.plan.onUndoListens)
                Note(stringResource(R.string.import_undo_listens_note))
            }

            else -> {
                on.leads.onHistory?.let {
                    OutlineButton(stringResource(R.string.import_history), it)
                    Note(stringResource(R.string.import_history_note))
                }
            }
        }
    }

@Composable
private fun Approve(state: ImportState, job: ImportJob, onApprove: () -> Unit) {
    val listens = job.stats.created
    MainButton(
        when {
            job.isListens -> pluralStringResource(R.plurals.import_approve_listens, listens, numeral(listens))
            job.isCapture -> stringResource(R.string.import_approve_capture)
            else -> stringResource(R.string.import_approve)
        },
        onApprove,
        enabled = state.canApprove && !(job.isListens && listens == 0),
        working = state.deciding
    )
}

@Composable
internal fun DiscardDialog(isCapture: Boolean, onCancel: () -> Unit, onDiscard: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(stringResource(R.string.import_discard_title)) },
    text = {
        Text(stringResource(if (isCapture) R.string.import_discard_body_capture else R.string.import_discard_body))
    },
    confirmButton = {
        TextButton(onDiscard) { Text(stringResource(R.string.import_discard), color = AaruTheme.colors.danger) }
    },
    dismissButton = { TextButton(onCancel) { Text(stringResource(Design.string.cancel)) } }
)

@Composable
internal fun Remove(words: Int, deciding: Boolean, onClick: () -> Unit) =
    TextButton(onClick, Modifier.fillMaxWidth(), enabled = !deciding) {
        Text(stringResource(words), color = AaruTheme.colors.danger)
    }
