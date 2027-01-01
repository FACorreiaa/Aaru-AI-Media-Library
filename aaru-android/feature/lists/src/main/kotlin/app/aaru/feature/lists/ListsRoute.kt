package app.aaru.feature.lists

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.CatalogHit
import app.aaru.shelf.SaidToasts
import java.util.UUID

/** Every list the user has. */
@Composable
public fun ListsRoute(
    onBack: () -> Unit,
    onOpen: (UUID) -> Unit,
    onHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val model = hiltViewModel<ListsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val words = rememberTextFieldState()
    val toasts = remember { SnackbarHostState() }
    LaunchedEffect(words, model) { snapshotFlow { words.text.toString() }.collect(model::type) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    SaidToasts(model.said, toasts, onUndo = {}, onHistory)
    ListsScreen(
        state = state,
        words = words,
        toasts = toasts,
        on = remember(model, onBack, onOpen) {
            ListsCallbacks(
                onBack = onBack,
                onRefresh = model::refresh,
                onOpen = { onOpen(it.id) },
                onName = model::name,
                onSave = model::save,
                onDelete = model::delete
            )
        },
        modifier = modifier
    )
}

/** Where one list leads. [onGraph] is its titles drawn in order. [onOpen] is a library item's page, and [onHit] that of a title not in the library. */
public class ListPlaces(
    public val onBack: () -> Unit,
    public val onOpen: (UUID) -> Unit,
    public val onHit: (CatalogHit) -> Unit,
    public val onAddTitles: () -> Unit,
    public val onGraph: () -> Unit,
    public val onHistory: () -> Unit
)

/** The list [id]. */
@Composable
public fun ListRoute(id: UUID, places: ListPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<ListViewModel, ListViewModel.Factory> { it.create(id) }
    val state by model.state.collectAsStateWithLifecycle()
    val words = rememberTextFieldState()
    val toasts = remember { SnackbarHostState() }
    LaunchedEffect(words, model) { snapshotFlow { words.text.toString() }.collect(model::type) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    SaidToasts(model.said, toasts, onUndo = {}, places.onHistory)
    ListScreen(
        state = state,
        words = words,
        toasts = toasts,
        on = remember(model, places) {
            ListCallbacks(
                onBack = places.onBack,
                onRefresh = model::refresh,
                onAddTitles = places.onAddTitles,
                onGraph = places.onGraph,
                members = MemberCallbacks(
                    onOpen = { member -> member.entry?.let { places.onOpen(it.id) } ?: places.onHit(member.hit) },
                    onAdd = model::add,
                    onRemove = model::remove,
                    onMove = model::move
                )
            )
        },
        modifier = modifier
    )
}
