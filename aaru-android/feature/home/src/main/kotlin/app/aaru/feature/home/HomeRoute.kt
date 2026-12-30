package app.aaru.feature.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.aaru.shelf.AddToListSheet
import app.aaru.shelf.AddToListViewModel
import app.aaru.shelf.Listable
import app.aaru.shelf.SaidToasts

/** The Home tab. */
@Composable
public fun HomeRoute(places: HomePlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<HomeViewModel>()
    val capture = hiltViewModel<CaptureViewModel>()
    val listing = hiltViewModel<AddToListViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(model, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.follow() }
    }
    SaidToasts(model.said, toasts, model::undo)
    HomeScreen(
        state = state,
        toasts = toasts,
        on = remember(model, listing, places) {
            HomeCallbacks(
                places,
                onRefresh = model::refresh,
                marks = MarkCallbacks(model::tick, model::markSeason, model::setAside),
                onStep = model::step,
                discover = DiscoverCallbacks({ model.add(it.hit, it.kind, it.status) }) { listing.open(Listable(it)) },
                airing = AiringCallbacks(model::open, model::mark)
            )
        },
        modifier = modifier,
        composer = { Capturing(capture) }
    )
    CaptureLeads(capture, places.onImport)
    AddToListSheet(listing)
}
