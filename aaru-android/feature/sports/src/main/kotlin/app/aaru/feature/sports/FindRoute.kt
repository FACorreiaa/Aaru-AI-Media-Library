package app.aaru.feature.sports

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEntityList
import app.aaru.design.AaruSpace
import app.aaru.design.Choice
import app.aaru.design.ChoiceStrip
import app.aaru.design.FilterField
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.rules.ref
import app.aaru.shelf.failureWords

/** Finds the leagues, teams and players to follow. */
@Composable
public fun SportsFindRoute(places: SportsPlaces, modifier: Modifier = Modifier) {
    val model = hiltViewModel<FindViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val taps = rememberTaps(model.marking, toasts)
    val on = remember(model, places, taps) { FindCallbacks(places, taps, model::only, model::again) }
    FindScreen(state, model.words, toasts, on, modifier)
}

@Composable
internal fun FindScreen(
    state: FindState,
    words: TextFieldState,
    toasts: SnackbarHostState,
    on: FindCallbacks,
    modifier: Modifier = Modifier
) = SportsPage(stringResource(R.string.sports_find_title), toasts, on.to.onBack, modifier.imePadding()) {
    FilterField(
        words,
        stringResource(R.string.sports_find_hint),
        Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
        clear = stringResource(R.string.sports_find_clear)
    )
    ChoiceStrip(
        listOf(
            Choice<SportEntityKind?>(null, stringResource(R.string.sports_all)),
            Choice(SportEntityKind.league, stringResource(R.string.sports_leagues)),
            Choice(SportEntityKind.team, stringResource(R.string.sports_teams)),
            Choice(SportEntityKind.player, stringResource(R.string.sports_players))
        ),
        state.kind,
        on.onKind,
        stringResource(R.string.sports_find_kinds)
    )
    val rows = EntityTaps(state.marks, on.to, on.taps)
    val found = state.found
    when {
        found == null -> LazyColumn(Modifier.fillMaxSize()) {
            item("body") {
                Muted(
                    stringResource(R.string.sports_find_body),
                    Modifier.padding(AaruSpace.large),
                    lines = Int.MAX_VALUE
                )
            }
            picks(state.picks, rows)
            credit()
        }

        found.loading -> {
            val says = stringResource(R.string.sports_searching)
            CircularProgressIndicator(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(AaruSpace.section)
                    .semantics { contentDescription = says }
            )
        }

        else -> Found(found, rows, on.onAgain)
    }
}

@Composable
private fun ColumnScope.Found(found: Answer<SportEntityList>, rows: EntityTaps, onAgain: () -> Unit) {
    val list = found.value
    when {
        list == null || (list.items.isEmpty() && list.unavailable) -> LoadFailed(
            stringResource(R.string.sports_find_silent),
            found.problem?.let { failureWords(it) } ?: stringResource(R.string.sports_find_silent_body),
            onAgain
        )

        list.items.isEmpty() -> OwlMessage(
            stringResource(R.string.sports_find_nothing),
            stringResource(R.string.sports_find_nothing_body)
        )

        else -> FromTheTop(list.items.first().ref, Modifier.weight(1f)) {
            entities(list.items, rows)
            credit()
        }
    }
}
