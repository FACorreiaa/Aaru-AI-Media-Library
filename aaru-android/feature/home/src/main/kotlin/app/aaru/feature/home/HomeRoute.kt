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
import app.aaru.shelf.CaptureLeads
import app.aaru.shelf.CaptureViewModel
import app.aaru.shelf.Capturing
import app.aaru.shelf.Listable
import app.aaru.shelf.SaidToasts
import kotlinx.coroutines.launch

/** The Home tab. */
@Composable
public fun HomeRoute(places: HomePlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<HomeViewModel>()
    val capture = hiltViewModel<CaptureViewModel>()
    val requests = hiltViewModel<RequestsViewModel>()
    val listing = hiltViewModel<AddToListViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val asked by requests.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(model, requests, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { requests.follow() }
            model.follow()
        }
    }
    SaidToasts(model.said, toasts, model::undo)
    SaidToasts(requests.said, toasts, requests::undo)
    HomeScreen(
        state = state,
        toasts = toasts,
        on = remember(model, requests, listing, places) {
            HomeCallbacks(
                places,
                onRefresh = {
                    model.refresh()
                    requests.refresh()
                },
                marks = MarkCallbacks(
                    onTick = { model.tick(it) },
                    onSeason = { model.tick(it, season = true) },
                    model::setAside,
                    model::markWatched
                ),
                onStep = model::step,
                discover = DiscoverCallbacks(model::add) { listing.open(Listable(it)) },
                airing = AiringCallbacks(model::open, model::mark)
            )
        },
        modifier = modifier,
        requests = asked,
        onAnswer = requests::answer,
        composer = { Capturing(capture) }
    )
    CaptureLeads(capture, places.onImport)
    AddToListSheet(listing)
}
