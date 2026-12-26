package app.aaru.feature.library

import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import app.aaru.shelf.AddToListSheet
import app.aaru.shelf.AddToListViewModel
import app.aaru.shelf.Listable
import app.aaru.shelf.SaidToasts
import java.util.UUID

/**
 * The Library tab. It syncs each time it comes into view. [asked] is a status another screen wants it opened
 * on, every kind of it, and [onAsked] says that it has been.
 */
@Composable
public fun LibraryRoute(
    places: LibraryPlaces,
    modifier: Modifier = Modifier,
    asked: LibraryStatus? = null,
    onAsked: () -> Unit = {}
) {
    val model = hiltViewModel<LibraryViewModel>()
    val listing = hiltViewModel<AddToListViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val words = rememberTextFieldState()
    val toasts = remember { SnackbarHostState() }
    val opened by rememberUpdatedState(onAsked)
    LaunchedEffect(asked, model) {
        if (asked != null) {
            words.clearText()
            model.open(asked)
            opened()
        }
    }
    LaunchedEffect(words, model) { snapshotFlow { words.text.toString() }.collect(model::type) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    SaidToasts(model.said, toasts, model::undo, places.onHistory)
    LibraryScreen(
        state = state,
        words = words,
        toasts = toasts,
        on = remember(model, listing, places) {
            LibraryCallbacks(
                to = places,
                onRefresh = model::refresh,
                onRows = model::showRows,
                filter = FilterCallbacks(model::choose, model::choose),
                titles = TitleCallbacks(
                    onOpen = { places.onOpen(it.id) },
                    onStep = model::step,
                    onMarkWatched = model::markWatched,
                    onList = { listing.open(Listable(it.title)) },
                    onRemove = model::remove
                )
            )
        },
        modifier = modifier
    )
    AddToListSheet(listing)
}

/** One Now group's own page (APP-018). */
@Composable
public fun NowGroupRoute(
    group: NowGroup,
    kind: MediaKind?,
    backlog: Boolean,
    onBack: () -> Unit,
    onOpen: (UUID) -> Unit,
    modifier: Modifier = Modifier
) {
    val model = hiltViewModel<NowGroupViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh(group) }
    SaidToasts(model.said, toasts, { model.undo(it, group) })
    NowGroupScreen(
        visit = NowVisit(group, kind, backlog),
        state = state,
        toasts = toasts,
        on = remember(model, onBack, onOpen, group) {
            NowGroupCallbacks(onBack, model::showRows, {
                onOpen(it.id)
            }) { item, step -> model.step(item, step, group) }
        },
        modifier = modifier
    )
}
