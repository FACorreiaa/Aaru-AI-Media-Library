package app.aaru.feature.calendar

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
import app.aaru.shelf.SaidToasts

/** The Calendar tab. */
@Composable
public fun CalendarRoute(places: CalendarPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<CalendarViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(model, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.follow() }
    }
    SaidToasts(model.said, toasts, model::undo)
    CalendarScreen(
        state = state,
        toasts = toasts,
        on = remember(model, places) {
            CalendarCallbacks(places, model::refresh, model::move, model::look, model::open, model::mark)
        },
        modifier = modifier
    )
}
