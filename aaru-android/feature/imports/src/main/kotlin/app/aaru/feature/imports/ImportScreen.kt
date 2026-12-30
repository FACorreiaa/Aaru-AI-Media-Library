package app.aaru.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportJob
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.rules.isCapture
import app.aaru.rules.isImported
import app.aaru.rules.isListens
import app.aaru.rules.isWorking
import app.aaru.rules.listName
import app.aaru.shelf.importName
import app.aaru.shelf.importStateWords
import java.util.UUID

/** One import: how far it is while it is matched, then the plan to approve, then what came of it. */
@Composable
internal fun ImportScreen(
    state: ImportState,
    toasts: SnackbarHostState,
    on: ImportCallbacks,
    modifier: Modifier = Modifier,
    end: @Composable () -> Unit = {}
) {
    var discarding by rememberSaveable { mutableStateOf(false) }
    val detail = state.detail
    val job = detail?.job
    ImportPage(
        if (job == null) stringResource(R.string.import_title) else importName(job),
        toasts,
        on.onBack,
        modifier,
        end
    ) {
        if (detail == null || job == null) {
            NotHere(state.problem, on.onRetry)
        } else {
            LazyColumn(
                Modifier
                    .widthIn(max = WIDEST)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(bottom = AaruSpace.xxlarge)
            ) {
                // Each row of a capture is the user's to choose, so they come before the yes.
                val choosesFirst = job.isCapture && job.state == ImportJob.State.planned
                block("state") { StateLine(job) }
                if (job.isWorking) block("ledger") { Working(job, state.deciding, on.plan.onDiscard) }
                if (job.state == ImportJob.State.failed) {
                    block("remove") { Remove(R.string.import_remove, state.deciding, on.plan.onDiscard) }
                }
                if (job.state == ImportJob.State.planned || job.isImported) {
                    block("counts") { Counts(job) }
                    if (choosesFirst) sections(state, detail, on)
                    block("decide") { Decide(state, job, on) { discarding = true } }
                    if (!choosesFirst) sections(state, detail, on)
                }
            }
        }
    }
    if (discarding && job != null) {
        DiscardDialog(job.isCapture, { discarding = false }) {
            discarding = false
            on.plan.onDiscard()
        }
    }
}

private fun LazyListScope.block(key: String, content: @Composable () -> Unit) = item(key) {
    Column(Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.medium)) { content() }
}

private fun LazyListScope.sections(state: ImportState, detail: ImportDetail, on: ImportCallbacks) {
    detail.listName?.let { name -> block("list") { SavedList(name, detail, on.leads.onList) } }
    state.sections.forEach { rows(it, detail.job, state.guessing, on.rows) }
}

@Composable
private fun StateLine(job: ImportJob) {
    val failed = job.state == ImportJob.State.failed
    Text(
        importStateWords(job),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = if (failed) AaruTheme.colors.danger else AaruTheme.colors.ink,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
    if (failed) job.errorSummary?.let { Note(it) }
}

@Composable
private fun Working(job: ImportJob, deciding: Boolean, onCancel: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        ImportLedger(job)
        Note(stringResource(if (job.isListens) R.string.import_leave_music else R.string.import_leave_library))
        // Once it is being worked on, the server lets it finish.
        if (job.state == ImportJob.State.queued) Remove(R.string.import_cancel, deciding, onCancel)
    }

@Composable
private fun SavedList(name: String, detail: ImportDetail, onList: (UUID) -> Unit) = Column {
    val planned = detail.job.state == ImportJob.State.planned
    Note(stringResource(if (planned) R.string.import_saves_list else R.string.import_saved_list, name))
    detail.listId?.takeUnless { planned }?.let { list ->
        TextButton({ onList(list) }) { Text(stringResource(R.string.import_open_list)) }
    }
}
