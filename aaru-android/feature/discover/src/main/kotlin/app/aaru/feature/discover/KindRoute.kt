package app.aaru.feature.discover

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.aaru.rules.MediaKind
import app.aaru.shelf.AddToListSheet
import app.aaru.shelf.AddToListViewModel
import app.aaru.shelf.CaptureLeads
import app.aaru.shelf.CaptureViewModel
import app.aaru.shelf.Capturing
import app.aaru.shelf.CatalogTaps
import app.aaru.shelf.Listable
import app.aaru.shelf.SaidToasts

/** Books, Manga or Music: the user's shelf of it, and then what is out there (NAV-002). */
@Composable
public fun KindRoute(kind: MediaKind, places: KindPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<KindViewModel, KindViewModel.Factory>(key = kind.name) { it.create(kind) }
    val capture = hiltViewModel<CaptureViewModel>()
    val listing = hiltViewModel<AddToListViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current
    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(model, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.follow() }
    }
    SaidToasts(model.said, toasts, model::undo)
    val music = if (kind == MediaKind.Music) musicViews(toasts, state.known.library, places.onOpen) else null
    KindScreen(
        state = state,
        toasts = toasts,
        on = remember(model, listing, places) {
            KindCallbacks(
                places,
                onRefresh = model::refresh,
                onAdd = { adding = true },
                cards = CatalogTaps(places.onOpen, places.onHit, model::add) { listing.open(Listable(it)) }
            )
        },
        modifier = modifier,
        music = music,
        composer = { Capturing(capture, booksOnly = true) }
    )
    if (adding) {
        ImportBooksSheet(
            onExport = {
                adding = false
                places.onImport(null)
            },
            onClose = { adding = false }
        ) { Capturing(capture, booksOnly = true) }
    }
    // After the sheet, so the question about AI sharing opens over it.
    CaptureLeads(capture) {
        adding = false
        places.onImport(it)
    }
    AddToListSheet(listing)
}
