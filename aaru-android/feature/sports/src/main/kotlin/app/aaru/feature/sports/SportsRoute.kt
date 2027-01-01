package app.aaru.feature.sports

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Sports, over the More tab. */
@Composable
public fun SportsRoute(places: SportsPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<SportsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    Following(model) { model.follow() }
    val taps = rememberTaps(model.marking, toasts)
    val on = remember(model, places, taps) {
        SportsCallbacks(places, taps, model::show, model::choose, model::swiped, model::refresh)
    }
    SportsScreen(state, toasts, on, modifier)
}
