package app.aaru.feature.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.ConcertPlace
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.FilterField
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.rules.detail

/** Picks the city to look for concerts around, the only place Aaru keeps, and removes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaceSheet(model: PlacesViewModel, onClose: () -> Unit, onChosen: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val chosen by rememberUpdatedState(onChosen)
    LaunchedEffect(model) { model.chosen.collect { chosen() } }
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onClose, sheetState = sheet, containerColor = AaruTheme.colors.paper) {
        PlacePicker(state, model.words, model::choose, model::forget)
    }
}

@Composable
internal fun PlacePicker(
    state: PlacesState,
    words: TextFieldState,
    onChoose: (ConcertPlace) -> Unit,
    onForget: () -> Unit
) = Column(
    Modifier
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AaruSpace.large)
        .padding(bottom = AaruSpace.large),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
) {
    SectionTitle(stringResource(R.string.places_title))
    FilterField(words, stringResource(R.string.places_city), clear = stringResource(R.string.places_clear))
    state.problem?.let {
        Text(
            problemWords(it),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = AaruTheme.colors.danger
        )
    }
    val found = state.found
    when {
        found != null && found.isEmpty() -> Muted(
            stringResource(R.string.places_none),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )

        found != null -> Column {
            found.distinct().forEach { place ->
                PlaceRow(place, place == state.saved, place == state.writing, state.writing == null) { onChoose(place) }
            }
        }

        state.searching -> Box(Modifier.fillMaxWidth().padding(AaruSpace.large), Alignment.Center) {
            val says = stringResource(R.string.places_searching)
            CircularProgressIndicator(Modifier.semantics { contentDescription = says })
        }

        else -> {
            state.saved?.let { Saved(it, removing = it == state.writing, onForget) }
            Muted(stringResource(R.string.places_body), lines = Int.MAX_VALUE)
        }
    }
}

@Composable
private fun Saved(place: ConcertPlace, removing: Boolean, onForget: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    PlaceName(place, Modifier.weight(1f))
    val says = stringResource(R.string.places_remove_this, place.name)
    TextButton(onForget, Modifier.semantics { contentDescription = says }, enabled = !removing) {
        Text(
            stringResource(R.string.places_remove),
            color = if (removing) AaruTheme.colors.muted else AaruTheme.colors.danger
        )
    }
}

@Composable
private fun PlaceRow(place: ConcertPlace, isSaved: Boolean, saving: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val busy = stringResource(Design.string.working)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .semantics {
                selected = isSaved
                if (saving) stateDescription = busy
            }
            .heightIn(min = 56.dp)
            .padding(vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlaceName(place, Modifier.weight(1f))
        when {
            saving -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)

            isSaved -> Icon(
                painterResource(Design.drawable.ic_check),
                contentDescription = null,
                tint = AaruTheme.colors.accent
            )
        }
    }
}

@Composable
private fun PlaceName(place: ConcertPlace, modifier: Modifier) = Column(modifier) {
    Text(place.name)
    place.detail?.let { Muted(it) }
}

@Composable
private fun problemWords(problem: PlaceProblem): String = when (problem) {
    PlaceProblem.NotSearched -> stringResource(R.string.places_failed)
    is PlaceProblem.NotSaved -> problem.why.words(R.string.places_not_saved)
    is PlaceProblem.NotRemoved -> problem.why.words(R.string.places_not_removed)
}

@Composable
private fun CallResult.Failure.words(what: Int): String = when (this) {
    CallResult.Offline -> stringResource(Design.string.offline)
    is CallResult.Refused -> message ?: stringResource(what)
}
