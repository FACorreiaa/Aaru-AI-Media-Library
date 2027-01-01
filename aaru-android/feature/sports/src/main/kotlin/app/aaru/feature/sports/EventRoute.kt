package app.aaru.feature.sports

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.design.AaruTheme

/** One match or card, by the provider's id. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun SportEventRoute(id: String, places: SportsPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<EventViewModel, EventViewModel.Factory> { it.create(id) }
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    var choosing by rememberSaveable { mutableStateOf(false) }
    Following(model) { model.follow() }
    LaunchedEffect(model) { model.saved.collect { choosing = false } }
    val taps = rememberTaps(model.marking, toasts)
    val on = remember(model, places, taps) {
        EventCallbacks(places, taps, model::refresh, model::foldTable, onCountry = { choosing = true })
    }
    EventScreen(state, toasts, on, modifier)
    if (choosing) {
        val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
        ModalBottomSheet({ choosing = false }, sheetState = sheet, containerColor = AaruTheme.colors.paper) {
            CountryPicker(
                CountryState(state.detail.value?.watchCountryCode, state.saving, state.notSaved),
                model::watchIn
            )
        }
    }
}
