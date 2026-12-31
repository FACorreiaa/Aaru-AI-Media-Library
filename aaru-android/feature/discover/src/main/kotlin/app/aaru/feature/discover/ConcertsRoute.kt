package app.aaru.feature.discover

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.show
import java.time.LocalDate
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Music's albums and its concerts, or null where the server has no concerts. */
@Composable
internal fun musicViews(toasts: SnackbarHostState): MusicViews? {
    val model = hiltViewModel<ConcertsViewModel>()
    val places = hiltViewModel<PlacesViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current
    val words = LocalResources.current
    val browser = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var view by rememberSaveable { mutableStateOf(MusicView.Albums) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    // It answers at once when the user has allowed it before, and when they said no for good.
    val mayLook = rememberLauncherForActivityResult(RequestPermission()) { yes ->
        if (yes) model.useMyLocation() else model.notAllowed()
    }
    LaunchedEffect(model, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.follow() } }
    LaunchedEffect(model, toasts, words) {
        // A problem stays on screen until it is closed, so the next one takes its place.
        model.problems.collectLatest { toasts.show(Toast(words.getString(it.words), ToastTone.Problem)) }
    }
    if (choosing) {
        PlaceSheet(places, onClose = { choosing = false }) {
            choosing = false
            model.ask { it.copy(point = null) }
        }
    }
    val on = remember(model, places, browser, mayLook, words) {
        ConcertCallbacks(
            onRefresh = model::refresh,
            onArtists = { model.readArtists() },
            near = NearCallbacks(
                onCity = {
                    // "Choose a city" is what a problem with the user's own place asks for.
                    toasts.currentSnackbarData?.dismiss()
                    places.open()
                    choosing = true
                },
                onMyLocation = {
                    toasts.currentSnackbarData?.dismiss()
                    mayLook.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                },
                onSavedPlace = { model.ask { it.copy(point = null) } },
                onRadius = { radius -> model.ask { it.copy(radius = radius) } },
                onAnywhere = { anywhere -> model.ask { it.copy(anywhere = anywhere) } }
            ),
            artist = ArtistCallbacks(model.artist::search, model.artist::pick, model.artist::pickAll),
            listed = ListedCallbacks(
                onRetry = { model.list(again = true) },
                onMore = model::more,
                onTickets = { page ->
                    runCatching { browser.openUri(page) }.onFailure {
                        val said = words.getString(R.string.concerts_no_browser)
                        scope.launch { toasts.show(Toast(said, ToastTone.Problem)) }
                    }
                }
            )
        )
    }
    if (!state.available) return null
    return MusicViews(view, { view = it }) { ConcertsPane(state, model.artist.words, LocalDate.now(), on) }
}

@get:StringRes
private val ConcertProblem.words: Int
    get() = when (this) {
        ConcertProblem.NotAllowed -> R.string.concerts_not_allowed
        ConcertProblem.NotFound -> R.string.concerts_not_found
        ConcertProblem.NotLoaded -> R.string.concerts_not_loaded
        ConcertProblem.NoMore -> R.string.concerts_no_more
    }
