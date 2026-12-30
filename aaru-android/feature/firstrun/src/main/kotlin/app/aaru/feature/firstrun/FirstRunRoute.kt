package app.aaru.feature.firstrun

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.Onboarding.Step

/**
 * A new account's first screens, once, in place of the app (ONB-001). It ends by saying so to `FirstRun`. The
 * import pages are another feature's, so the app puts them in as [history].
 */
@Composable
public fun FirstRunRoute(modifier: Modifier = Modifier, history: @Composable (HistoryPlace) -> Unit) {
    val model = hiltViewModel<FirstRunViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val on = remember(model) {
        FirstRunCallbacks(
            onChange = model::change,
            moves = Moves(model::next, model::back, model::skip),
            onRows = model::loadRows,
            onAnswer = model::answer,
            onBring = model::bring
        )
    }
    FirstRunScreen(state, on, history, modifier) { kind, wide -> Picker(kind, state, wide, on) }
}

@Composable
internal fun FirstRunScreen(
    state: FirstRunState,
    on: FirstRunCallbacks,
    history: @Composable (HistoryPlace) -> Unit,
    modifier: Modifier = Modifier,
    picker: @Composable (Kind, Boolean) -> Unit
) {
    // While a screen saves, back waits like the buttons do.
    BackHandler(enabled = state.canGoBack, onBack = on.moves.onBack)
    BoxWithConstraints(modifier) {
        val wide = maxWidth >= WIDE
        // The screens come in from the side the flow moves to.
        AnimatedContent(
            state.screen,
            transitionSpec = {
                val from = if (state.forward) 1 else -1
                slideInHorizontally { it * from } togetherWith slideOutHorizontally { -it * from }
            },
            label = "first run"
        ) { screen ->
            when (screen) {
                Screen.AiSharing -> AiSharingScreen(state, on)

                is Screen.Of -> when (val step = screen.step) {
                    Step.Kinds -> KindsScreen(state, wide, on)

                    is Step.Pick -> picker(step.kind, wide)

                    Step.Favorites -> FavoritesScreen(state, wide, on)

                    Step.Related -> RelatedScreen(state, wide, on)

                    Step.History -> HistoryScreen(state, on, history)

                    // The rules leave it out until there is push (AND-040).
                    Step.Notifications -> Unit
                }
            }
        }
    }
}

@Composable
private fun Picker(kind: Kind, state: FirstRunState, wide: Boolean, on: FirstRunCallbacks) {
    val finder = hiltViewModel<TitleFinder>(key = kind.name)
    val found by finder.found.collectAsStateWithLifecycle()
    val words = rememberTextFieldState()
    LaunchedEffect(words, finder, kind) {
        snapshotFlow { words.text.toString() }.collect { finder.find(it, kind.media) }
    }
    PickerScreen(kind, state, words, found, wide, on)
}

private val WIDE = 760.dp
