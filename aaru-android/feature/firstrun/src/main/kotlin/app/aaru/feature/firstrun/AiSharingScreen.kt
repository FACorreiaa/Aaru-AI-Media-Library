package app.aaru.feature.firstrun

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.aaru.design.MainButton
import app.aaru.design.OutlineButton
import app.aaru.design.whole
import app.aaru.shelf.AiSharingDetails
import app.aaru.shelf.R as Shelf

/**
 * "Let Aaru use AI with your data?" (PRV-002), before anything goes to the AI provider. The words are
 * the same on every client. Both answers are the same size: neither is the quiet one.
 */
@Composable
internal fun AiSharingScreen(state: FirstRunState, on: FirstRunCallbacks, modifier: Modifier = Modifier) = FirstRunPage(
    head = PageHead(stringResource(Shelf.string.sharing_title), stringResource(Shelf.string.sharing_lead)),
    ways = state.ways(on),
    tall = true,
    modifier = modifier,
    foot = {
        ProblemLine(state.problem)
        OutlineButton(
            stringResource(R.string.sharing_decline),
            { on.onAnswer(false) },
            enabled = !state.busy,
            working = state.answering == false
        )
        MainButton(
            stringResource(Shelf.string.sharing_allow),
            { on.onAnswer(true) },
            enabled = !state.busy,
            working = state.answering == true
        )
    }
) {
    whole("details") { AiSharingDetails() }
}
