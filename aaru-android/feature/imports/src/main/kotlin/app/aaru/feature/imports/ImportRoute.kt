package app.aaru.feature.imports

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.ImportJob
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.show
import app.aaru.rules.isListens
import app.aaru.rules.kindOf
import java.text.NumberFormat
import java.util.UUID
import kotlinx.coroutines.launch

/** The import [id]. */
@Composable
public fun ImportRoute(id: UUID, places: ImportPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<ImportViewModel, ImportViewModel.Factory> { it.create(id) }
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val job by rememberUpdatedState(state.detail?.job)
    WhileInView(model) { model.watch() }
    DecidedEffect(model, toasts, places.onBack)
    ImportScreen(
        state = state,
        toasts = toasts,
        on = remember(model, places, scope) {
            ImportCallbacks(
                onBack = places.onBack,
                onRetry = { scope.launch { model.watch() } },
                plan = PlanCallbacks(model::approve, model::discard, model::undoListens),
                rows = RowCallbacks(
                    onLeaveOut = model::leaveOut,
                    onFind = { row -> places.onFind(row, job?.kindOf(row)) },
                    onMatchAll = model::guess
                ),
                leads = ImportLeads(places.onHistory, places.onList)
            )
        },
        modifier = modifier,
        end = places.end
    )
}

@Composable
private fun DecidedEffect(model: ImportViewModel, toasts: SnackbarHostState, onGone: () -> Unit) {
    val words = LocalResources.current
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(model, toasts, words) {
        model.decided.collect { came ->
            if (came == Decided.Gone) {
                gone()
            } else {
                launch {
                    val undone = toasts.show(came.toast(words))
                    if (undone) (came as? Decided.Approved)?.job?.actionId?.let(model::undo)
                }
            }
        }
    }
}

private fun Decided.toast(words: Resources): Toast = when (this) {
    is Decided.Approved ->
        Toast(job.approvedWords(words), actionLabel = job.actionId?.let { words.getString(Design.string.undo) })

    Decided.Undone, Decided.Gone -> Toast(words.getString(Design.string.said_undone), ToastTone.Quiet)

    is Decided.Failed -> Toast(why.words(words), ToastTone.Problem)

    Decided.CatalogSilent -> Toast(words.getString(R.string.import_catalog_silent), ToastTone.Problem)
}

/** "Imported 12 titles · filled in 3". */
private fun ImportJob.approvedWords(words: Resources): String {
    val numbers = NumberFormat.getIntegerInstance(words.configuration.locales[0])
    val added = words.getQuantityString(
        if (isListens) R.plurals.import_said_listens else R.plurals.import_said_imported,
        stats.created,
        numbers.format(stats.created)
    )
    return if (stats.updated > 0 && !isListens) {
        words.getString(R.string.import_said_filled, added, numbers.format(stats.updated))
    } else {
        added
    }
}
